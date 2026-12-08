import type {
  MarketingDraft,
  SyntheticRetailDataset,
  TransferProposal,
} from "./types.js";

function assertNonNegative(value: number, field: string): void {
  if (!Number.isFinite(value) || value < 0) throw new Error(`${field} cannot be negative`);
}

export function validateSyntheticDataset(dataset: SyntheticRetailDataset): void {
  const storeIds = new Set(dataset.stores.map((store) => store.id));
  const productSkus = new Set(dataset.products.map((product) => product.sku));
  const customerIds = new Set(dataset.customers.map((customer) => customer.customer_id));

  for (const lot of dataset.inventory_lots) {
    if (!storeIds.has(lot.store_id)) throw new Error(`Inventory lot references unknown store: ${lot.store_id}`);
    if (!productSkus.has(lot.sku)) throw new Error(`Inventory lot references unknown SKU: ${lot.sku}`);
    assertNonNegative(lot.quantity_on_hand, "quantity_on_hand is negative");
    assertNonNegative(lot.unit_cost, "unit_cost is negative");
    assertNonNegative(lot.selling_price, "selling_price is negative");
    if (Date.parse(lot.expiry_date) < Date.parse(lot.received_at)) {
      throw new Error("expiry_date cannot be before received_at");
    }
  }

  for (const sale of dataset.sales_history) {
    if (!storeIds.has(sale.store_id)) throw new Error(`Sale event references unknown store: ${sale.store_id}`);
    if (!productSkus.has(sale.sku)) throw new Error(`Sale event references unknown SKU: ${sale.sku}`);
    assertNonNegative(sale.quantity, "sale quantity is negative");
    assertNonNegative(sale.unit_price, "sale unit_price is negative");
  }

  for (const cost of dataset.transfer_costs) {
    if (!storeIds.has(cost.source_store_id) || !storeIds.has(cost.destination_store_id)) {
      throw new Error("Transfer cost references unknown store");
    }
    if (cost.source_store_id === cost.destination_store_id) throw new Error("Transfer cost source and destination must differ");
    assertNonNegative(cost.distance_km, "distance_km is negative");
    assertNonNegative(cost.fixed_cost, "fixed_cost is negative");
    assertNonNegative(cost.cost_per_unit, "cost_per_unit is negative");
  }

  for (const consent of dataset.customer_consents) {
    if (!customerIds.has(consent.customer_id)) throw new Error(`Consent references unknown customer: ${consent.customer_id}`);
  }

  for (const campaign of dataset.campaign_outcomes) {
    if (!storeIds.has(campaign.store_id)) throw new Error("Campaign references unknown store");
    if (!productSkus.has(campaign.sku)) throw new Error("Campaign references unknown SKU");
    assertNonNegative(campaign.discount_percentage, "campaign discount is negative");
    assertNonNegative(campaign.conversions, "campaign conversions is negative");
  }
}

export function validateTransferProposal(
  proposal: TransferProposal,
  dataset: SyntheticRetailDataset,
  asOf: string,
): void {
  const lot = dataset.inventory_lots.find((item) => item.lot_id === proposal.lot_id);
  if (!lot) throw new Error(`Transfer references unknown inventory lot: ${proposal.lot_id}`);
  if (lot.store_id !== proposal.source_store_id || lot.sku !== proposal.sku) {
    throw new Error("Transfer source does not match inventory lot");
  }
  if (!Number.isFinite(proposal.quantity) || proposal.quantity <= 0) throw new Error("Transfer quantity must be positive");
  if (proposal.quantity > lot.quantity_on_hand) throw new Error("Transfer quantity exceeds inventory");
  if (proposal.quantity > proposal.source_expected_surplus) throw new Error("Transfer quantity exceeds surplus");
  if (proposal.quantity > proposal.destination_expected_demand) throw new Error("Transfer quantity exceeds destination demand");
  if (Date.parse(lot.expiry_date) <= Date.parse(asOf)) throw new Error("Cannot transfer an expired lot");
  const destination = dataset.stores.find((store) => store.id === proposal.destination_store_id);
  if (!destination) throw new Error("Transfer references unknown destination store");
  if (!proposal.storage_compatible || !destination.supported_storage.includes(lot.storage_type)) {
    throw new Error("Transfer storage is incompatible");
  }
}

export function validateMarketingDraft(draft: MarketingDraft, dataset: SyntheticRetailDataset): void {
  const consentByCustomer = new Map(dataset.customer_consents.map((consent) => [consent.customer_id, consent]));
  for (const customerId of draft.audience_customer_ids) {
    const consent = consentByCustomer.get(customerId);
    if (!consent?.marketing_allowed) throw new Error(`Marketing consent missing for customer ${customerId}`);
  }
}

