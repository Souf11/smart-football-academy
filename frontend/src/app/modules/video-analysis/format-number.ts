export function formatNumber(value: number | null, digits = 0): string {
  return value === null ? '' : value.toLocaleString('fr-FR', { minimumFractionDigits: digits, maximumFractionDigits: digits });
}
