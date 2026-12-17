export const customerGrantGroups = [
  { title: '业务记录（包含记录正文及执行人员）', fields: [['records:followups', '查看及记录客户跟进'], ['records:activities', '查看及记录活动'], ['records:entitlements', '查看及登记权益服务']] },
  { title: '联系信息', fields: [['phone', '手机号'], ['email', '邮箱'], ['mall:收货人', '收货人'], ['mall:收货地址', '收货地址']] },
  { title: '会员信息', fields: [['customerType', '客户类型'], ['source', '来源'], ['membershipNumber', '会员编号'], ['isMember', '是否为会员'], ['membershipExpiresOn', '会员到期日'], ['mall:会员备注', '会员备注'], ['mall:会员权益已省金额', '会员权益已省金额'], ['mall:活动参与次数', '活动参与次数'], ['mall:未中奖次数', '未中奖次数']] },
  { title: '订单信息', fields: [['mall:订单编号', '订单编号'], ['mall:交易单号', '交易单号'], ['mall:商品信息', '商品信息'], ['mall:订单金额', '订单金额'], ['mall:实付金额', '实付金额'], ['mall:订单状态', '订单状态'], ['mall:下单时间', '下单时间'], ['mall:支付状态', '支付状态']] },
  { title: '物流信息', fields: [['mall:快递公司', '快递公司'], ['mall:快递单号', '快递单号']] },
]

export function canonicalCustomerGrants(fields: string[]) {
  const aliases: Record<string, string> = { 'mall:手机号': 'phone', 'mall:会员到期日': 'membershipExpiresOn', membershipTier: 'isMember', membershipStatus: 'isMember' }
  const supported = new Set(customerGrantGroups.flatMap(group => group.fields.map(([key]) => key)))
  return [...new Set(fields.map(key => aliases[key] ?? key).filter(key => supported.has(key)))]
}
