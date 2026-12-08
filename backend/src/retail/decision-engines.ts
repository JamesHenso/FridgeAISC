import type {
  PromotionPolicy,
  PromotionProposal,
  RiskCase,
  SyntheticRetailDataset,
  TransferDestination,
  TransferProposal,
} from "./types.js";
import { validateTransferProposal } from "./validation.js";

const DAY_MS = 86_400_000;
const SALES_WINDOW_DAYS = 60;

function round(value: number): number {
  return Number(value.toFixed(2));
}

function averageDailySales(
  dataset: SyntheticRetailDataset,
  storeId: string,
  sku: string,
  asOf: string,
): number {
  const end = Date.parse(asOf);
  const start = end - SALES_WINDOW_DAYS * DAY_MS;
  const units = dataset.sales_history
    .filter((sale) => sale.store_id === storeId
      && sale.sku === sku
      && Date.parse(sale.sold_at) >= start
      && Date.parse(sale.sold_at) < end)
    .reduce((sum, sale) => sum + sale.quantity, 0);
  return round(units / SALES_WINDOW_DAYS);
}

export function findTransferDestinations(
  dataset: SyntheticRetailDataset,
  riskCase: RiskCase,
  asOf: string,
): TransferDestination[] {
  const sourceLot = dataset.inventory_lots.find((lot) => lot.lot_id === riskCase.lot_id);
  if (!sourceLot) throw new Error(`Unknown inventory lot: ${riskCase.lot_id}`);
  if (Date.parse(sourceLot.expiry_date) <= Date.parse(asOf)) return [];

  return dataset.stores
    .filter((store) => store.id !== sourceLot.store_id)
    .flatMap((store) => {
      const route = dataset.transfer_costs.find((cost) =>
        cost.source_store_id === sourceLot.store_id && cost.destination_store_id === store.id);
      if (!route || route.estimated_hours >= riskCase.features.days_to_expiry * 24) return [];
      const storageCompatible = store.supported_storage.includes(sourceLot.storage_type);
      if (!storageCompatible) return [];

      const destinationStock = dataset.inventory_lots
        .filter((lot) => lot.store_id === store.id && lot.sku === sourceLot.sku)
        .reduce((sum, lot) => sum + lot.quantity_on_hand, 0);
      const expectedSales = averageDailySales(dataset, store.id, sourceLot.sku, asOf)
        * riskCase.features.days_to_expiry;
      const demand = Math.max(0, Math.floor(round(expectedSales - destinationStock)));
      const maxQuantity = Math.max(0, Math.floor(Math.min(
        sourceLot.quantity_on_hand,
        riskCase.features.expected_surplus,
        demand,
      )));
      if (maxQuantity === 0) return [];
      const cost = round(route.fixed_cost + route.cost_per_unit * maxQuantity);
      return [{
        source_store_id: sourceLot.store_id,
        destination_store_id: store.id,
        expected_demand: demand,
        max_transfer_quantity: maxQuantity,
        distance_km: route.distance_km,
        estimated_hours: route.estimated_hours,
        estimated_transfer_cost: cost,
        storage_compatible: true,
        net_waste_value_after_cost: round(maxQuantity * sourceLot.unit_cost - cost),
        data_origin: "SYNTHETIC" as const,
      }];
    })
    .sort((left, right) =>
      right.net_waste_value_after_cost - left.net_waste_value_after_cost
      || right.expected_demand - left.expected_demand
      || left.distance_km - right.distance_km);
}

export function simulateTransfer(
  dataset: SyntheticRetailDataset,
  riskCase: RiskCase,
  destination: TransferDestination,
  requestedQuantity: number,
  asOf: string,
): TransferProposal {
  if (!Number.isInteger(requestedQuantity) || requestedQuantity <= 0) {
    throw new Error("Transfer quantity must be a positive integer");
  }
  if (requestedQuantity > destination.max_transfer_quantity) {
    throw new Error("Requested quantity exceeds maximum transfer quantity");
  }
  const route = dataset.transfer_costs.find((cost) =>
    cost.source_store_id === riskCase.store_id
    && cost.destination_store_id === destination.destination_store_id);
  if (!route) throw new Error("Transfer route is unavailable");
  const proposal: TransferProposal = {
    id: `TRANSFER_${riskCase.id}_${destination.destination_store_id}`,
    risk_case_id: riskCase.id,
    lot_id: riskCase.lot_id,
    sku: riskCase.sku,
    source_store_id: riskCase.store_id,
    destination_store_id: destination.destination_store_id,
    quantity: requestedQuantity,
    source_expected_surplus: riskCase.features.expected_surplus,
    destination_expected_demand: destination.expected_demand,
    distance_km: destination.distance_km,
    transfer_cost: round(route.fixed_cost + route.cost_per_unit * requestedQuantity),
    days_to_expiry: riskCase.features.days_to_expiry,
    storage_compatible: destination.storage_compatible,
    explanation: `Transfer ${requestedQuantity} synthetic units to ${destination.destination_store_id}; destination demand is ${destination.expected_demand}, distance is ${destination.distance_km} km, and simulated cost is ${round(route.fixed_cost + route.cost_per_unit * requestedQuantity)}.`,
    status: "DRAFT",
    data_origin: "SYNTHETIC",
  };
  validateTransferProposal(proposal, dataset, asOf);
  return proposal;
}

export function simulatePromotion(
  dataset: SyntheticRetailDataset,
  riskCase: RiskCase,
  remainingQuantity: number,
  policy: PromotionPolicy,
): PromotionProposal | null {
  if (remainingQuantity <= 0) return null;
  const lot = dataset.inventory_lots.find((item) => item.lot_id === riskCase.lot_id);
  if (!lot) throw new Error(`Unknown inventory lot: ${riskCase.lot_id}`);
  const quantity = Math.min(Math.floor(remainingQuantity), Math.floor(riskCase.features.expected_surplus));
  if (quantity <= 0) return null;

  for (const discountPercentage of [10, 20, 30, 40]) {
    const expectedUnits = Math.min(quantity, Math.max(1, Math.ceil(quantity * discountPercentage / 20)));
    if (expectedUnits < quantity) continue;
    const discountedUnitPrice = lot.selling_price * (1 - discountPercentage / 100);
    const revenue = round(discountedUnitPrice * expectedUnits);
    const margin = round(revenue - lot.unit_cost * expectedUnits);
    if (policy.prevent_negative_margin && margin < 0) continue;
    const fullPriceRevenue = lot.selling_price * expectedUnits;
    return {
      id: `PROMOTION_${riskCase.id}`,
      risk_case_id: riskCase.id,
      lot_id: riskCase.lot_id,
      sku: riskCase.sku,
      store_id: riskCase.store_id,
      quantity_to_promote: quantity,
      discount_percentage: discountPercentage,
      expected_units_sold: expectedUnits,
      expected_revenue: revenue,
      expected_margin: margin,
      estimated_waste_avoided: round(expectedUnits * lot.unit_cost),
      discount_cost: round(fullPriceRevenue - revenue),
      explanation: `${discountPercentage}% synthetic promotion is expected to sell ${expectedUnits} residual units for revenue ${revenue} and margin ${margin}.`,
      status: "DRAFT",
      data_origin: "SYNTHETIC",
    };
  }
  return null;
}

export function selectEligibleAudience(
  dataset: SyntheticRetailDataset,
  category: string,
  storeIds: string[],
): string[] {
  const consent = new Map(dataset.customer_consents.map((item) => [item.customer_id, item.marketing_allowed]));
  return dataset.customers
    .filter((customer) => consent.get(customer.customer_id) === true)
    .filter((customer) => customer.preferred_categories.includes(category))
    .filter((customer) => customer.store_affinity.some((storeId) => storeIds.includes(storeId)))
    .map((customer) => customer.customer_id)
    .sort();
}

