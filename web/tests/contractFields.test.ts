import assert from 'node:assert/strict'
import test from 'node:test'
import { extractContractFields, parseMonthlySalary } from '../src/components/crm/contractFields.ts'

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

test('proposes a numeric monthly amount without replacing the original clauses', () => {
  const fields = extractContractFields('劳务合同\n劳务报酬与结算：\n（一）应付 ５,０００.２５ 元/月；\n（二）甲方每月 4 日支付。')
  assert.equal(fields.monthlySalary, '5000.25')
  assert.match(fields.compensation ?? '', /5,000\.25/)
  assert.equal(extractContractFields('月薪：¥ 5000 元').monthlySalary, '5000')
  assert.equal(extractContractFields('劳务报酬：每月 0 元。').monthlySalary, '0')
})

test('does not infer monthly pay from ranges, conflicting rates, nonmonthly units or payment dates', () => {
  for (const compensation of [
    '4000 至 6000 元/月', '4000-6000 元/月', '每月 4000 元起', '5000.125 元/月', '500 元/天', '5000 港元/月',
    '试用期 4000 元/月，转正 6000 元/月', '次月 4 日支付，每小时 50 元',
  ]) assert.equal(extractContractFields('劳务报酬：' + compensation).monthlySalary, undefined, compensation)
})

test('manual monthly pay validates accounting precision and keeps zero distinct from blank', () => {
  assert.equal(parseMonthlySalary(''), undefined)
  assert.equal(parseMonthlySalary('0.00'), 0)
  assert.equal(parseMonthlySalary('5000.25'), 5000.25)
  for (const bad of ['-1', '5,000', '5000元/月', '1e3', '5000.001', '10000000000']) {
    assert.throws(() => parseMonthlySalary(bad), /月度报酬/)
  }
})

test('drops a separated OCR 2 only when the complete mobile or resident ID is recognizable', () => {
  const idCore = '00000019990101123'
  const weights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
  const id = idCore + '10X98765432'[weights.reduce((sum, weight, i) => sum + weight * Number(idCore[i]), 0) % 11]
  const fields = extractContractFields('劳务合同\n乙方：张木\n身份证号：' + id + '　２   手机号：138 0000 0000　2\n第一条 合同期限：')
  assert.equal(fields.idNumber, id)
  assert.equal(fields.phoneNumber, '13800000000')
  const malformed = extractContractFields('乙方：张木\n身份证号：' + id + '2\n手机号：138000000002')
  assert.equal(malformed.idNumber, undefined)
  assert.equal(malformed.phoneNumber, undefined)
  assert.equal(extractContractFields('乙方：张木\n身份证号：000000199901011234 2').idNumber, undefined)
  assert.equal(extractContractFields('乙方：张木\n手机号：13800000000 9').phoneNumber, undefined)
  assert.equal(extractContractFields('乙方：张木\n电话：010-88888888').phoneNumber, '010-88888888')
})
