import type {
  CampaignOutcome,
  CustomerConsent,
  CustomerProfile,
  InventoryLot,
  Product,
  SaleEvent,
  Store,
  SyntheticRetailDataset,
  TransferCost,
} from "./types.js";
import { validateSyntheticDataset } from "./validation.js";

const DAY_MS = 86_400_000;

function seededRandom(seed: number): () => number {
  let value = seed >>> 0;
  return () => {
    value += 0x6d2b79f5;
    let next = value;
    next = Math.imul(next ^ (next >>> 15), next | 1);
    next ^= next + Math.imul(next ^ (next >>> 7), next | 61);
    return ((next ^ (next >>> 14)) >>> 0) / 4_294_967_296;
  };
}

function isoAt(referenceMs: number, dayOffset: number): string {
  return new Date(referenceMs + dayOffset * DAY_MS).toISOString();
}

const PRODUCT_CATALOG: Array<Omit<Product, "data_origin"> & { unit_cost: number; selling_price: number }> = [
  { sku: "SKU_RICEBALL_TUNA", product_name: "Cơm nắm cá ngừ", category: "READY_MEAL", storage_type: "CHILLED", shelf_life_days: 4, unit_cost: 1.2, selling_price: 2.5 },
  { sku: "SKU_YOGURT", product_name: "Sữa chua", category: "DAIRY", storage_type: "CHILLED", shelf_life_days: 14, unit_cost: 0.7, selling_price: 1.5 },
  { sku: "SKU_MILK", product_name: "Sữa tươi", category: "DAIRY", storage_type: "CHILLED", shelf_life_days: 10, unit_cost: 1.1, selling_price: 2.1 },
  { sku: "SKU_CHICKEN_SALAD", product_name: "Salad gà", category: "READY_MEAL", storage_type: "CHILLED", shelf_life_days: 3, unit_cost: 2.2, selling_price: 4.5 },
  { sku: "SKU_BEEF_SANDWICH", product_name: "Bánh mì bò", category: "READY_MEAL", storage_type: "CHILLED", shelf_life_days: 3, unit_cost: 2.0, selling_price: 4.2 },
  { sku: "SKU_TOFU", product_name: "Đậu hũ", category: "PLANT_PROTEIN", storage_type: "CHILLED", shelf_life_days: 7, unit_cost: 0.8, selling_price: 1.8 },
  { sku: "SKU_SALMON", product_name: "Cá hồi", category: "SEAFOOD", storage_type: "CHILLED", shelf_life_days: 4, unit_cost: 5.0, selling_price: 8.9 },
  { sku: "SKU_SHRIMP", product_name: "Tôm đông lạnh", category: "SEAFOOD", storage_type: "FROZEN", shelf_life_days: 90, unit_cost: 4.2, selling_price: 7.8 },
  { sku: "SKU_BANANA", product_name: "Chuối", category: "FRUIT", storage_type: "AMBIENT", shelf_life_days: 6, unit_cost: 0.5, selling_price: 1.2 },
  { sku: "SKU_APPLE", product_name: "Táo", category: "FRUIT", storage_type: "CHILLED", shelf_life_days: 21, unit_cost: 0.8, selling_price: 1.7 },
  { sku: "SKU_STRAWBERRY", product_name: "Dâu tây", category: "FRUIT", storage_type: "CHILLED", shelf_life_days: 5, unit_cost: 2.4, selling_price: 4.8 },
  { sku: "SKU_SPINACH", product_name: "Rau bina", category: "VEGETABLE", storage_type: "CHILLED", shelf_life_days: 5, unit_cost: 0.9, selling_price: 1.9 },
  { sku: "SKU_TOMATO", product_name: "Cà chua", category: "VEGETABLE", storage_type: "AMBIENT", shelf_life_days: 8, unit_cost: 0.7, selling_price: 1.5 },
  { sku: "SKU_MUSHROOM", product_name: "Nấm", category: "VEGETABLE", storage_type: "CHILLED", shelf_life_days: 6, unit_cost: 1.2, selling_price: 2.6 },
  { sku: "SKU_EGGS", product_name: "Trứng gà", category: "PROTEIN", storage_type: "CHILLED", shelf_life_days: 21, unit_cost: 1.8, selling_price: 3.4 },
  { sku: "SKU_CHICKEN", product_name: "Ức gà", category: "PROTEIN", storage_type: "CHILLED", shelf_life_days: 5, unit_cost: 3.0, selling_price: 5.5 },
  { sku: "SKU_BREAD", product_name: "Bánh mì lát", category: "BAKERY", storage_type: "AMBIENT", shelf_life_days: 5, unit_cost: 1.0, selling_price: 2.2 },
  { sku: "SKU_CROISSANT", product_name: "Bánh sừng bò", category: "BAKERY", storage_type: "AMBIENT", shelf_life_days: 3, unit_cost: 0.9, selling_price: 2.0 },
  { sku: "SKU_JUICE", product_name: "Nước cam", category: "BEVERAGE", storage_type: "CHILLED", shelf_life_days: 12, unit_cost: 1.3, selling_price: 2.8 },
  { sku: "SKU_ICE_CREAM", product_name: "Kem vani", category: "DESSERT", storage_type: "FROZEN", shelf_life_days: 120, unit_cost: 1.5, selling_price: 3.2 },
];

export function generateSyntheticRetailData(seed: number, asOf: string): SyntheticRetailDataset {
  const random = seededRandom(seed);
  const referenceMs = Date.parse(asOf);
  if (!Number.isFinite(referenceMs)) throw new Error("asOf must be a valid ISO date");

  const stores: Store[] = [
    { id: "STORE_A", name: "Synthetic Central", latitude: 10.776, longitude: 106.7, supported_storage: ["AMBIENT", "CHILLED", "FROZEN"], data_origin: "SYNTHETIC" },
    { id: "STORE_B", name: "Synthetic Riverside", latitude: 10.79, longitude: 106.72, supported_storage: ["AMBIENT", "CHILLED", "FROZEN"], data_origin: "SYNTHETIC" },
    { id: "STORE_C", name: "Synthetic Market", latitude: 10.75, longitude: 106.68, supported_storage: ["AMBIENT", "CHILLED"], data_origin: "SYNTHETIC" },
  ];
  const products: Product[] = PRODUCT_CATALOG.map(({ unit_cost: _unitCost, selling_price: _sellingPrice, ...product }) => ({
    ...product,
    data_origin: "SYNTHETIC",
  }));

  const inventory_lots: InventoryLot[] = [];
  for (const store of stores) {
    for (const catalogProduct of PRODUCT_CATALOG) {
      const isGolden = catalogProduct.sku === "SKU_RICEBALL_TUNA";
      const quantity = isGolden
        ? store.id === "STORE_B" ? 5 : store.id === "STORE_A" ? 1 : 4
        : 2 + Math.floor(random() * 14);
      const daysToExpiry = isGolden ? 2 : 1 + Math.floor(random() * Math.min(12, catalogProduct.shelf_life_days));
      inventory_lots.push({
        lot_id: `LOT_${store.id}_${catalogProduct.sku.replace("SKU_", "")}`,
        store_id: store.id,
        sku: catalogProduct.sku,
        product_name: catalogProduct.product_name,
        category: catalogProduct.category,
        quantity_on_hand: quantity,
        received_at: isoAt(referenceMs, -Math.max(1, catalogProduct.shelf_life_days - daysToExpiry)),
        expiry_date: isoAt(referenceMs, daysToExpiry),
        unit_cost: catalogProduct.unit_cost,
        selling_price: catalogProduct.selling_price,
        storage_type: catalogProduct.storage_type,
        data_origin: "SYNTHETIC",
      });
    }
  }

  const sales_history: SaleEvent[] = [];
  for (const store of stores) {
    for (const product of products) {
      for (let day = 60; day >= 1; day -= 1) {
        let quantity: number;
        if (product.sku === "SKU_RICEBALL_TUNA") {
          quantity = store.id === "STORE_A" ? 2 : store.id === "STORE_B" ? day % 2 : day % 3 === 0 ? 1 : 0;
        } else {
          quantity = Math.floor(random() * 4);
        }
        const catalogProduct = PRODUCT_CATALOG.find((item) => item.sku === product.sku)!;
        sales_history.push({
          sale_id: `SALE_${store.id}_${product.sku}_${day}`,
          store_id: store.id,
          sku: product.sku,
          sold_at: isoAt(referenceMs, -day),
          quantity,
          unit_price: catalogProduct.selling_price,
          data_origin: "SYNTHETIC",
        });
      }
    }
  }

  const transferPairs: Array<[string, string, number]> = [
    ["STORE_A", "STORE_B", 4], ["STORE_B", "STORE_A", 4],
    ["STORE_A", "STORE_C", 7], ["STORE_C", "STORE_A", 7],
    ["STORE_B", "STORE_C", 9], ["STORE_C", "STORE_B", 9],
  ];
  const transfer_costs: TransferCost[] = transferPairs.map(([source, destination, distance]) => ({
    source_store_id: source,
    destination_store_id: destination,
    distance_km: distance,
    fixed_cost: 2,
    cost_per_unit: 0.5,
    estimated_hours: Number((0.25 + distance / 25).toFixed(2)),
    data_origin: "SYNTHETIC",
  }));

  const categories = [...new Set(products.map((product) => product.category))];
  const customers: CustomerProfile[] = Array.from({ length: 100 }, (_, index) => ({
    customer_id: `CUSTOMER_${String(index + 1).padStart(3, "0")}`,
    display_name: `Synthetic Customer ${index + 1}`,
    preferred_categories: [categories[Math.floor(random() * categories.length)], index % 4 === 0 ? "READY_MEAL" : categories[(index + 3) % categories.length]],
    store_affinity: [stores[index % stores.length].id, ...(index % 5 === 0 ? ["STORE_B"] : [])],
    data_origin: "SYNTHETIC",
  }));
  const customer_consents: CustomerConsent[] = customers.map((customer, index) => ({
    customer_id: customer.customer_id,
    marketing_allowed: index % 4 !== 3,
    channel: index % 2 === 0 ? "PUSH" : "EMAIL",
    updated_at: isoAt(referenceMs, -(index % 30)),
    data_origin: "SYNTHETIC",
  }));

  const campaign_outcomes: CampaignOutcome[] = Array.from({ length: 8 }, (_, index) => ({
    campaign_id: `CAMPAIGN_${index + 1}`,
    store_id: stores[index % stores.length].id,
    sku: products[index % products.length].sku,
    discount_percentage: [10, 15, 20, 25][index % 4],
    audience_size: 20 + index * 3,
    conversions: 3 + (index % 5),
    units_sold: 3 + (index % 5),
    data_origin: "SYNTHETIC",
  }));

  const result: SyntheticRetailDataset = {
    seed,
    as_of: new Date(referenceMs).toISOString(),
    stores,
    products,
    inventory_lots,
    sales_history,
    transfer_costs,
    customers,
    customer_consents,
    campaign_outcomes,
    data_origin: "SYNTHETIC",
  };
  validateSyntheticDataset(result);
  return result;
}

