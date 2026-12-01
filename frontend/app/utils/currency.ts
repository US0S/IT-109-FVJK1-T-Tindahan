const phpFormatter = new Intl.NumberFormat("en-PH", {
  style: "currency",
  currency: "PHP",
});

export function formatCentavos(amountInCentavos: number): string {
  return phpFormatter.format(amountInCentavos / 100);
}
