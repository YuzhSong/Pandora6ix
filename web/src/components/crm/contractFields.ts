export const contractTextFields = [
  { key: 'title', label: '合同名称', limit: 128 },
  { key: 'signerName', label: '签约人姓名', limit: 128 },
  { key: 'jobTitle', label: '岗位', limit: 128 },
  { key: 'workLocation', label: '工作地点', limit: 256 },
  { key: 'duties', label: '劳务内容与职责', limit: 2000 },
  { key: 'compensation', label: '报酬与结算', limit: 1000 },
] as const

type TextField = (typeof contractTextFields)[number]['key']
export type ContractCandidates = Partial<Record<TextField | 'startDate' | 'endDate' | 'idNumber' | 'phoneNumber' | 'gender', string>>

const clauseStart = /^(?:第[一二三四五六七八九十\d]+条|[一二三四五六七八九十]+[、．.]|甲[乙、]|甲方(?:负责|应|有权|支付)|乙方(?:依法|应|承诺|认为|负有)|本(?:协议|合同)|(?:合同|协议)期限|(?:工作|服务|劳务)地点|(?:工作|劳务)岗位|(?:岗位|员工|工作)职责|工作内容|劳务内容|(?:劳务|劳动)报酬|(?:签字|签章|签署|备注)[：:])/u
const termDate = /(\d{4})\s*(?:年|[-/.])\s*(\d{1,2})\s*(?:月|[-/.])\s*(\d{1,2})\s*日?/g
const articlePrefix = /^(?:第[一二三四五六七八九十\d]+条|[一二三四五六七八九十\d]+[、.])\s*/u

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

export function extractContractFields(text: string): ContractCandidates {
  const lines = text.normalize('NFKC').split(/\r?\n/u)
    .map(line => line.replace(/[ \t]+/gu, ' ').trim()).filter(Boolean)
  const values: ContractCandidates = {}
  const signerHeader = lines.findIndex(line => /^乙方(?:\([^)]*\))?\s*[:：]/u.test(line))
  if (signerHeader >= 0) {
    const header = lines.slice(signerHeader, signerHeader + 8)
    const end = header.findIndex((line, index) => index > 0 && /^(?:第[一二三四五六七八九十\d]+条|根据|鉴于|本(?:合同|协议))/u.test(line))
    const identity = header.slice(0, end < 0 ? header.length : end).join(' ')
    const id = identity.match(/(?:居民)?身份证(?:件)?(?:号码|号)?\s*:?\s*([0-9]{17}[0-9Xx]|[0-9]{15})(?!\d)/u)?.[1]
    const phone = identity.match(/(?:联系电话|电话号码|手机号|手机|电话)\s*:?\s*([+]?\d[\d ()-]{4,22}\d)(?!\d)/u)?.[1]?.trim()
    const gender = identity.match(/性别\s*:?\s*([男女])/u)?.[1]
    if (id) values.idNumber = id.toUpperCase()
    if (phone) values.phoneNumber = phone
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
