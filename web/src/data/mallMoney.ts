export const ORDER_SAVINGS_LABEL = '本单已省金额'

const currency = new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY' })

export function displayAmount(value?: string | null) {
  if (!value?.trim()) return '—'
  // Preserve the last cent even for order amounts outside the safe JS integer range.
  const amount = /^(\d+)(?:\.(\d{1,2}))?$/.exec(value)
  if (!amount) return value
  return currency.formatToParts(BigInt(amount[1])).map(part =>
    part.type === 'fraction' ? (amount[2] ?? '').padEnd(2, '0') : part.value,
  ).join('')
}
