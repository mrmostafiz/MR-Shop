import type { Product, ShopSettings } from '../types';

export interface LowStockProductAlert {
  product: Product;
  effectiveThreshold: number;
  deficit: number;
  isOutOfStock: boolean;
}

export interface InventoryAlertSummary {
  items: LowStockProductAlert[];
  outOfStockCount: number;
  lowStockOnlyCount: number;
  signature: string;
  isBannerVisible: boolean;
}

export function getEffectiveThreshold(product: Product, settings: ShopSettings): number {
  const shopDefault = Math.max(1, Math.trunc(settings.defaultMinStockThreshold || 5));
  if (settings.useGlobalMinStockThreshold) return shopDefault;
  return product.minStockAlert > 0 ? product.minStockAlert : shopDefault;
}

export function isProductBelowThreshold(product: Product, settings: ShopSettings): boolean {
  if (product.status !== 'ACTIVE') return false;
  return product.currentStock <= getEffectiveThreshold(product, settings);
}

export function evaluateInventoryAlerts(
  products: Product[],
  settings: ShopSettings
): InventoryAlertSummary {
  const items: LowStockProductAlert[] = products
    .filter((p) => p.status === 'ACTIVE')
    .map((product) => {
      const effectiveThreshold = getEffectiveThreshold(product, settings);
      if (product.currentStock <= effectiveThreshold) {
        return {
          product,
          effectiveThreshold,
          deficit: Math.max(0, effectiveThreshold - product.currentStock),
          isOutOfStock: product.currentStock <= 0,
        };
      }
      return null;
    })
    .filter((x): x is LowStockProductAlert => x !== null)
    .sort((a, b) => {
      if (a.isOutOfStock !== b.isOutOfStock) return a.isOutOfStock ? -1 : 1;
      if (a.product.currentStock !== b.product.currentStock) {
        return a.product.currentStock - b.product.currentStock;
      }
      if (a.deficit !== b.deficit) return b.deficit - a.deficit;
      return a.product.name.localeCompare(b.product.name);
    });

  const outOfStockCount = items.filter((i) => i.isOutOfStock).length;
  const lowStockOnlyCount = items.length - outOfStockCount;
  const signature = [...items]
    .sort((a, b) => a.product.uuid.localeCompare(b.product.uuid))
    .map((i) => `${i.product.uuid}:${i.product.currentStock}:${i.effectiveThreshold}`)
    .join('|');

  const notifyEnabled = settings.notifyLowStock !== false;
  const isBannerVisible =
    notifyEnabled && items.length > 0 && (settings.dismissedLowStockSignature || '') !== signature;

  return {
    items,
    outOfStockCount,
    lowStockOnlyCount,
    signature,
    isBannerVisible,
  };
}
