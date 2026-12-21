import assert from 'node:assert/strict'
import test from 'node:test'
import { extractContractFields } from '../src/components/crm/contractFields.ts'

test('extracts a fixed monthly rate from a numbered pay clause without a separate section heading', () => {
  const fields = extractContractFields(`劳务合同
（一）劳务报酬标准：   5,000.25 元/月   ；
（二）劳务费用支付方式和时间：甲方每月 5 日前以银行汇款形式支付乙方上一个月的劳务报酬。`)
  assert.match(fields.compensation ?? '', /5,000\.25 元\/月/u)
  assert.equal(fields.monthlySalary, '5000.25')
})

test('a numbered pay standard needs a monthly rate even when the payment schedule is monthly', () => {
  for (const rate of ['6000元', '6000元/年', '5000至6000元/月']) {
    const fields = extractContractFields(`（一）报酬标准：${rate}；\n（二）甲方每月 5 日前支付。`)
    assert.equal(fields.monthlySalary, undefined, rate)
  }
})

test('extracts a role inside the duties clause without merging it into the standalone responsibilities', () => {
  const fields = extractContractFields(`劳务合同
乙方（劳务人员）：
姓名：林青 性别：女
第一条 本协议期限为10个月，自2026年12月4日起至2027年10月3日止。
第二条 乙方承担的劳务内容、要求为：岗位为Web前端开发工程师。
职责：完成网页功能开发、接口联调和缺陷修复。
第三条 乙方承诺按约定提供劳务。`)
  assert.equal(fields.jobTitle, 'Web前端开发工程师')
  assert.equal(fields.duties, '完成网页功能开发、接口联调和缺陷修复。')
  assert.equal(fields.startDate, '2026-12-04')
  assert.equal(fields.endDate, '2027-10-03')
})

test('extracts the signer, term, role, duties and compensation from Chinese contract text', () => {
  const fields = extractContractFields(`劳务协议书
甲方（用工单位）：示例公司
乙方（劳务人员）：
姓名 林青 性别 女
第一条 本协议期限为一年，自 2026 年 12 月 4 日至 2027 年 12 月 3 日止。
第二条 岗位：运营顾问
工作地点：杭州市
乙方承担的劳务内容、要求为：编制运营报告。
负责每月业务回顾。
第三条 甲方支付乙方劳务报酬的标准、方式、时间：
（一）每月 5000 元。
（二）次月 10 日通过银行转账。
第四条 乙方依法缴纳个人所得税。`)
  assert.deepEqual(fields, {
    title: '劳务协议书', signerName: '林青', gender: 'FEMALE', startDate: '2026-12-04', endDate: '2027-12-03',
    jobTitle: '运营顾问', workLocation: '杭州市', duties: '编制运营报告。\n负责每月业务回顾。',
    compensation: '(一)每月 5000 元。\n(二)次月 10 日通过银行转账。', monthlySalary: '5000',
  })
})

test('leaves template blanks and incidental signing or birth dates out of the extracted fields', () => {
  const fields = extractContractFields(`劳务合同
乙方（提供劳务人员）：姓名　　　　性别
出生日期 1985年5月7日
本协议期限为　　年，自　　 年　 月　 日至　　 年　 月　 日止。
乙方承担的劳务内容、要求为：________
乙方承诺遵守协议。
甲方支付乙方劳务报酬的标准、方式、时间：____
乙方依法缴纳个人所得税。
签署日期：2026年12月4日`)
  assert.equal(fields.signerName, undefined)
  assert.equal(fields.duties, undefined)
  assert.equal(fields.compensation, undefined)
  assert.equal(fields.startDate, undefined)
  assert.equal(fields.endDate, undefined)
})

test('extracts personnel identity only from the employee header', () => {
  const fields = extractContractFields(`劳务合同
甲方：示例公司 联系电话：010-88888888
乙方：姓名 林青 性别 女
身份证号：000000199901011234
联系电话：13800000000
本协议期限为一年。
岗位：客户专员`)
  assert.equal(fields.signerName, '林青')
  assert.equal(fields.idNumber, '000000199901011234')
  assert.equal(fields.phoneNumber, '13800000000')
  assert.equal(fields.gender, 'FEMALE')
  assert.equal(fields.jobTitle, '客户专员')
})

test('flags a trailing extra digit without filling either identity field', () => {
  const fields = extractContractFields(`劳务合同
乙方：姓名 林青 性别 女
身份证号：11010519491231002X 2 手机号：13800000000 2
本协议期限为一年。`)
  assert.equal(fields.idNumber, undefined)
  assert.equal(fields.phoneNumber, undefined)
  assert.match(fields.identityWarning ?? '', /身份证号、电话号码/u)
})

test('normalizes standard phone spacing and never treats a salary range as a fixed amount', () => {
  const fields = extractContractFields(`劳务合同
乙方：姓名 林青
身份证号：110105 19491231 002X 手机号：138 0000 0000
本协议期限为一年。
劳务报酬：每月 5000 至 6000 元。`)
  assert.equal(fields.idNumber, '11010519491231002X')
  assert.equal(fields.phoneNumber, '13800000000')
  assert.equal(fields.monthlySalary, undefined)
  assert.equal(fields.identityWarning, undefined)
})
