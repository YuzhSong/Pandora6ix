export const contractTextFields = [
  { key: 'title', label: '合同名称', limit: 128 },
  { key: 'signerName', label: '签约人姓名', limit: 128 },
  { key: 'jobTitle', label: '岗位', limit: 128 },
  { key: 'workLocation', label: '工作地点', limit: 256 },
  { key: 'duties', label: '劳务内容与职责', limit: 2000 },
  { key: 'compensation', label: '报酬与结算', limit: 1000 },
] as const

type TextField = (typeof contractTextFields)[number]['key']
export type ContractCandidates = Partial<Record<TextField | 'startDate' | 'endDate' | 'idNumber' | 'phoneNumber' | 'gender' | 'monthlySalary', string>> & { identityWarning?: string }

const clauseStart = /^(?:第[一二三四五六七八九十\d]+条|[一二三四五六七八九十]+[、．.]|甲[乙、]|甲方(?:负责|应|有权|支付)|乙方(?:依法|应|承诺|认为|负有)|本(?:协议|合同)|(?:合同|协议)期限|(?:工作|服务|劳务)地点|(?:工作|劳务)岗位|(?:岗位|员工|工作)职责|工作内容|劳务内容|(?:劳务|劳动)报酬|(?:签字|签章|签署|备注)[：:])/u
const termDate = /(\d{4})\s*(?:年|[-/.])\s*(\d{1,2})\s*(?:月|[-/.])\s*(\d{1,2})\s*日?/g
const articlePrefix = /^(?:第[一二三四五六七八九十\d]+条|[一二三四五六七八九十\d]+[、.])\s*/u
const subsectionPrefix = /^\([一二三四五六七八九十\d]+\)\s*/u

function isoDate(match: RegExpMatchArray) {
  const value = [match[1], match[2].padStart(2, '0'), match[3].padStart(2, '0')].join('-')
  const date = new Date(value + 'T00:00:00Z')
  return Number.isNaN(date.getTime()) || date.toISOString().slice(0, 10) !== value ? undefined : value
}

function fieldValue(value: string, limit: number) {
  const clean = value.replace(/^[\s_:：（）□—-]+|[\s_□—-]+$/gu, '').trim()
  return /[\p{L}\p{N}]/u.test(clean) && !/^(?:待填写|待定|空白|无|元[。.]?|[xX×*]+)$/u.test(clean)
    ? clean.slice(0, limit) : undefined
}

function clauseValue(lines: string[], label: RegExp, limit: number) {
  for (const [index, line] of lines.entries()) {
    const clause = line.replace(articlePrefix, '')
    const match = clause.match(label)
    if (!match) continue
    const rest = [clause.slice(match[0].length)]
    for (const continuation of lines.slice(index + 1, index + 5)) {
      if (clauseStart.test(continuation)) break
      rest.push(continuation)
    }
    const value = fieldValue(rest.join('\n'), limit)
    if (value) return value
  }
}

function inlineValue(lines: string[], label: RegExp, limit: number) {
  for (const line of lines) {
    const value = line.replace(articlePrefix, '').match(label)?.[1]
    const clean = value && fieldValue(value, limit)
    if (clean) return clean
  }
}

export function parseMonthlySalary(value: string): number | undefined {
  const text = value.trim()
  if (!text) return undefined
  if (!/^\d{1,10}(?:\.\d{1,2})?$/u.test(text)) throw new Error('月度报酬须为非负数字，最多 10 位整数和 2 位小数。')
  return Number(text)
}

const currencyNumber = String.raw`(?:\d{1,3}(?:,\d{3})+|\d{1,10})(?:\.\d{1,2})?`
const monthUnit = /^(?:元\s*[/／]\s*月|元\s*(?:每月|\/\s*个月)|元月薪)/u
const monthlyPrefix = /(?:每月(?:[基本固定]*\s*(?:工资|薪资|报酬)|支付|为)?|(?:基本)?月(?:度)?(?:工资|薪资|薪酬|报酬|薪))\s*(?:为|[:=])?\s*(?:人民币|[¥￥])?\s*$/u

function monthlyPay(compensation: string) {
  const found = new Set<number>()
  for (const match of compensation.matchAll(new RegExp(currencyNumber, 'gu'))) {
    const left = compensation.slice(0, match.index)
    const right = compensation.slice(match.index! + match[0].length).trimStart()
    // Avoid treating the upper bound of a range as a stand-alone monthly rate.
    if (/[\d,.]\s*$/u.test(left) && /[\d,.]$/u.test(left)) continue
    if (/(?:\d|元|万)\s*(?:[-–—~～]|至|到)\s*(?:人民币|[¥￥])?\s*$/u.test(left)) continue
    if (/(?:起|以上|以下|左右|不等|(?:元)?\s*(?:[-–—~～]|至|到)\s*\d)/u.test(right.match(/^[^。;\n]*/u)?.[0].slice(0, 18) ?? '')) continue
    if (!monthUnit.test(right) && !(monthlyPrefix.test(left) && /^元(?!\s*[/／]\s*[日天小时年])/u.test(right))) continue
    // Explicit comparisons/ceilings are not confirmed amounts.
    if (/(?:不少于|不低于|不超过|最高|最低|约)\s*(?:人民币|[¥￥])?\s*$/u.test(left)) continue
    const canonical = match[0].replaceAll(',', '')
    if (/^\d{1,10}(?:\.\d{1,2})?$/u.test(canonical)) found.add(Number(canonical))
  }
  return found.size === 1 ? String(found.values().next().value) : undefined
}

function validIdChecksum(value: string) {
  if (!/^\d{17}[0-9X]$/u.test(value)) return false
  const weights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
  const sum = weights.reduce((total, weight, index) => total + weight * Number(value[index]), 0)
  return value[17] === '10X98765432'[sum % 11]
}

function readIdentityNumber(candidate: string) {
  const value = candidate.trim().toUpperCase()
  if (/^(?:\d{17}[0-9X]|\d{15})$/u.test(value)) return value
  const compact = value.replaceAll(' ', '')
  if (validIdChecksum(compact)) return compact
}

function readPhoneNumber(candidate: string) {
  const value = candidate.trim()
  const mobile = /^(?:\+86[ -]?)?1[3-9]\d[ -]?\d{4}[ -]?\d{4}$/u
  if (mobile.test(value)) return value.replace(/[ -]/gu, '')
  if (/^(?:\+86[ -]?)?\(?0(?:10|2\d|[3-9]\d{2})\)?[ -]?\d{7,8}$/u.test(value)
    || /^\d{7,8}$/u.test(value)
    || /^\+(?!86)[1-9]\d{7,14}$/u.test(value)) return value
}

export function extractContractFields(text: string): ContractCandidates {
  const lines = text.normalize('NFKC').split(/\r?\n/u)
    .map(line => line.replace(/[ \t]+/gu, ' ').trim()).filter(Boolean)
  const values: ContractCandidates = {}
  const signerHeader = lines.findIndex(line => /^乙方(?:\([^)]*\))?\s*[:：]/u.test(line))
  if (signerHeader >= 0) {
    const header = lines.slice(signerHeader, signerHeader + 8)
    const end = header.findIndex((line, index) => index > 0 && /^(?:第[一二三四五六七八九十\d]+条|根据|鉴于|本(?:合同|协议))/u.test(line))
    const identity = header.slice(0, end < 0 ? header.length : end).join('\n')
    const idRaw = identity.match(/(?:居民)?身份证(?:件)?(?:号码|号)?[ :]*([\dXx][\dXx ]*)/u)?.[1]
    const phoneRaw = identity.match(/(?:联系电话|电话号码|手机号|手机|电话)[ :]*([\d+(][\d+ ()-]*)/u)?.[1]
    const id = idRaw && readIdentityNumber(idRaw)
    const phone = phoneRaw && readPhoneNumber(phoneRaw)
    const gender = identity.match(/性别\s*:?\s*([男女])/u)?.[1]
    if (id) values.idNumber = id.toUpperCase()
    if (phone) values.phoneNumber = phone
    const invalid = [idRaw && !id ? '身份证号' : '', phoneRaw && !phone ? '电话号码' : ''].filter(Boolean)
    if (invalid.length) values.identityWarning = `请核对${invalid.join('、')}，识别出的号码格式异常。`
    if (gender) values.gender = gender === '男' ? 'MALE' : 'FEMALE'
  }
  const title = lines.slice(0, 8).find(line => /^(?:[\p{L}]{0,18})(?:劳务|劳动|用工|返聘|聘用)(?:合同|协议)(?:书)?$/u.test(line))
  if (title) values.title = title
  let inSignerHeader = false
  for (const line of lines.slice(0, 28)) {
    const label = line.match(/^(?:(?:签约人|员工|乙方)姓名\s*:|乙方(?:\((?:劳务人员|提供劳务人员|劳动者|受聘人)[^)]*\))?\s*(?::\s*(?:姓名)?|姓名))[\s:]*/u)
      ?? (inSignerHeader ? line.match(/^姓名[\s:]*/u) : null)
    inSignerHeader = /^乙方(?:\([^)]*\))?\s*:\s*$/u.test(line)
    if (!label) continue
    const name = line.slice(label[0].length).split(/\s*(?:性别|年龄|居民身份证|身份证|联系电话|电话|住址|民族|出生日期|[,;])/u, 1)[0].trim()
    if (/^[\p{Script=Han}·]{2,20}$|^[A-Za-z]+(?:[ .'-][A-Za-z]+){0,7}$/u.test(name)
      && !/(?:应当|认为|工作|负有|人员|盖章|签名|签字|同意|承诺|劳务|甲方)/u.test(name)) {
      values.signerName = name
      break
    }
  }
  values.jobTitle = inlineValue(lines, /^(?:岗位(?:名称)?|职务|(?:工作|服务|劳务)岗位)\s*:\s*([^;,。]+)/u, 128)
    ?? inlineValue(lines, /^(?:乙方(?:应)?承担的)?(?:劳务|工作|服务)内容(?:\s*[,、和]\s*要求)?(?:\s*为)?\s*[:。.]?\s*岗位(?:名称)?\s*(?:为|:)\s*([^;,。]+)/u, 128)
  values.workLocation = inlineValue(lines, /^(?:工作|服务|劳务)地点\s*:\s*([^;,。]+)/u, 256)
  values.duties = clauseValue(lines, /^职责\s*:/u, 2000)
    ?? clauseValue(lines, /^(?:乙方(?:应)?承担的)?(?:(?:岗位|员工|工作)职责|(?:劳务|工作|服务)内容(?:\s*[,、和]\s*要求)?)(?:\s*为)?\s*[:。.]?/u, 2000)
  values.compensation = clauseValue(lines, /^(?:甲方(?:向|支付)乙方)?(?:劳务|劳动|服务)报酬(?:的?标准(?:\s*[,、和]\s*(?:支付)?方式)?(?:\s*[,、和]\s*(?:支付)?时间)?|支付标准)?\s*[:。.]?/u, 1000)
    ?? clauseValue(lines.map(line => line.replace(articlePrefix, '').replace(subsectionPrefix, '')),
      /^(?:(?:劳务|劳动|服务)?报酬|工资|薪资|薪酬)\s*标准\s*(?:为|:)/u, 1000)
  const monthlyLabel = /^(?:\([一二三四五六七八九十\d]+\)\s*)?(?:每月工资|(?:基本)?月(?:度)?(?:工资|薪资|薪酬|报酬|薪))\s*(?:为|:)/u
  const salaryText = [values.compensation, ...lines.filter(line => monthlyLabel.test(line.replace(articlePrefix, '')))]
    .filter(Boolean).join('\n')
  const salary = monthlyPay(salaryText)
  if (salary !== undefined) values.monthlySalary = salary
  const termIndex = lines.findIndex(line => /(?:合同|协议|服务|用工|劳务)期限|(?:合同|协议|服务)有效期|开始日期/u.test(line))
  if (termIndex !== -1) {
    const term = lines.slice(termIndex, termIndex + 3).join(' ')
    const dates = [...term.matchAll(termDate)]
    if (dates.length >= 2) {
      const start = isoDate(dates[0])
      const end = isoDate(dates[1])
      const between = term.slice(dates[0].index! + dates[0][0].length, dates[1].index)
      if (start && end && end >= start && /^\s*(?:起)?\s*(?:至|到|[-—~]|[,;]?\s*(?:结束|到期)日期\s*:)\s*$/u.test(between)) {
        values.startDate = start
        values.endDate = end
      }
    }
  }
  return values
}
