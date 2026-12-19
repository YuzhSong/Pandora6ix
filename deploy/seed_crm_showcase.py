"""Populate a local showcase enterprise through the shared CRM API."""
import argparse
from datetime import date, datetime, time, timedelta, timezone
from getpass import getpass
import json
from pathlib import Path
from urllib.error import URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener
from uuid import uuid4


# Source, source ID, customer type, display name, contact, membership or None.
CUSTOMERS = (
    ("MALL", "MALL-24081", "PERSONAL", "林知夏", None, ("MEM-24081", 270)),
    ("MALL", "MALL-24116", "PERSONAL", "许闻溪", None, ("MEM-24116", -25)),
    ("MALL", "MALL-24227", "PERSONAL", "陈书禾", None, None),
    ("MALL", "MALL-24302", "PERSONAL", "沈南乔", None, ("MEM-24302", 104)),
    ("TICKETING", "TK-25137", "PERSONAL", "周予安", None, ("MEM-25137", 182)),
    ("TICKETING", "TK-25202", "PERSONAL", "顾清禾", None, ("MEM-25202", -46)),
    ("TICKETING", "TK-25280", "PERSONAL", "方亦舟", None, None),
    ("OFFLINE", "EV-26083", "ENTERPRISE", "青屿创意工作室", "唐小满", None),
    ("OFFLINE", "EV-26108", "ENTERPRISE", "云桥商业策划有限公司", "程星晚", None),
    ("OFFLINE", "EV-26115", "ENTERPRISE", "和野文化交流中心", "邵明川", None),
    ("OFFLINE", "EV-26137", "PERSONAL", "叶知遥", None, None),
    ("OTHER", "BD-26012", "ENTERPRISE", "澄石品牌顾问有限公司", "卢静宜", None),
    ("OFFLINE", "EV-26149", "PERSONAL", "梁静言", None, ("MEM-26149", 355)),
    ("MALL", "MALL-24378", "PERSONAL", "苏念微", None, ("MEM-24378", 320)),
    ("OFFLINE", "EV-26152", "ENTERPRISE", "白榆艺术事务所", "陆文心", None),
    ("OTHER", "BD-26028", "PERSONAL", "杨明澈", None, None),
)

# Days relative to the showcase date, plus manually selected customer references.
EVENTS = (
    ("艺术家工作室私享参访", 10, "上海 · 徐汇艺术区", ("MALL-24081", "EV-26083")),
    ("城市音乐会观演", 17, "南京 · 音乐厅", ("TK-25137", "MALL-24302")),
    ("西湖茶叙", 24, "杭州 · 西湖", ("EV-26108", "MALL-24227")),
    ("画廊藏品导览", -12, "上海 · 西岸", ("EV-26152", "MALL-24378", "EV-26149")),
    ("建筑与生活主题晚餐", -5, "苏州 · 平江路", ("BD-26012", "EV-26149", "BD-26028")),
    ("江南园林周末参访", 35, "苏州 · 园林", ("MALL-24302", "TK-25137", "MALL-24378")),
)

# Negative day offsets supply examples across several months.
AWARDS = (
    ("MALL-24081", 0, "GIFT", "冬季香氛礼盒", 980),
    ("MALL-24302", -4, "DRAW", "戴森吹风机", 2990),
    ("TK-25137", -12, "GIFT", "艺术家设计陶瓷杯", 680),
    ("EV-26149", -35, "GIFT", "高端护肤旅行套装", 1280),
    ("MALL-24378", -41, "DRAW", "设计师便携音箱", 1890),
    ("MALL-24081", -49, "GIFT", "手工调香体验礼盒", 880),
    ("TK-25137", -73, "DRAW", "室内乐演出票双人套票", 1200),
    ("MALL-24302", -83, "GIFT", "小产区精品茶礼盒", 560),
)


CONTACTS = (
    ("MALL-24081", -2, "回访冬季香氛礼盒收货情况"),
    ("MALL-24378", 3, "电话确认画廊导览后的交流意向"),
    ("EV-26149", 8, "确认周末园林参访时间"),
)

DEMO_ACCESS = Path.home() / ".pandora6ix-dev2" / "run" / "demo-access.json"

MALL_FIELDS = ("序号", "用户名称", "会员到期日", "会员备注", "会员权益已省金额", "活动参与次数", "未中奖次数",
               "订单编号", "收货人", "手机号", "收货地址", "交易单号", "快递公司", "快递单号", "商品信息",
               "订单金额", "实付金额", "订单状态", "下单时间", "支付状态")
ORDER_FIELDS = MALL_FIELDS[7:]

FULL_GRANTS = ["customerType", "source", "contactName", "phone", "email",
               "membershipNumber", "isMember", "membershipExpiresOn",
               "records:followups", "records:activities", "records:entitlements"]
FULL_GRANTS.extend("mall:" + field for field in MALL_FIELDS)

# (source customer id, activityType, title, note, days ago)
ACTIVITIES = (
    ("MALL-24081", "VISIT", "金卡会员到店回访", "回访会员活动体验，客户对专场活动表现出兴趣。", 3),
    ("MALL-24116", "SALON", "银卡会员沙龙邀约", "邀约参加周末会员沙龙，客户确认出席。", 7),
    ("MALL-24302", "SERVICE", "会员权益核销", "核销会员生日礼遇，客户满意度良好。", 12),
    ("TK-25137", "SALON", "演出观演团活动", "组织年卡会员观演，客户反馈活动安排周到。", 5),
    ("TK-25202", "VISIT", "年卡续费沟通", "到店沟通年卡续费方案，客户表示考虑中。", 9),
    ("EV-26083", "OTHER", "企业客户拜访", "上门拜访企业客户，洽谈下一阶段合作。", 4),
    ("EV-26108", "SERVICE", "专场活动策划", "为企业客户提供专场活动策划方案。", 14),
    ("BD-26012", "VISIT", "品牌合作洽谈", "与品牌顾问公司洽谈联合活动合作。", 6),
)

# (source customer id, method, content, feedback, outcome, days ago, next days)
FOLLOWUPS = (
    ("MALL-24081", "PHONE", "电话确认金卡会员专属活动参与意向", "客户愿意参加", "已登记报名", 2, 12),
    ("MALL-24116", "WECHAT", "微信推送银卡会员沙龙邀请", "客户回复确认出席", "待活动当天提醒", 6, 3),
    ("MALL-24302", "IN_PERSON", "到店沟通会员权益使用情况", "客户希望增加权益种类", "已反馈运营团队", 11, 20),
    ("TK-25137", "PHONE", "电话确认演出观演团行程", "客户确认参加", "行程已发送", 4, 8),
    ("TK-25202", "WECHAT", "微信推送年卡续费优惠", "客户暂缓续费", "下月再次跟进", 8, 30),
    ("EV-26083", "IN_PERSON", "上门拜访企业客户洽谈合作", "客户有合作意向", "待提供报价", 3, 10),
    ("EV-26108", "EMAIL", "邮件发送专场活动策划方案", "客户要求补充预算明细", "已补充发送", 13, 7),
    ("BD-26012", "PHONE", "电话沟通联合活动合作细节", "需进一步确认排期", "等待对方回复", 5, 15),
)


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def local_api(base_url):
    url = urlsplit(base_url)
    if (url.scheme != "http" or url.hostname not in {"127.0.0.1", "::1"}
            or url.username or url.password or url.path not in {"", "/"}
            or url.query or url.fragment or url.port is None):
        raise ValueError("请指定标准演示后端的本机地址，例如 http://127.0.0.1:8080。")
    opener = build_opener(ProxyHandler({}), NoRedirect())
    headers = {"Content-Type": "application/json", "X-Client-Source": "WEB"}

    def request(path, body=None, *, method=None):
        data = json.dumps(body).encode("utf-8") if body is not None else None
        req = Request(base_url.rstrip("/") + "/api/v1" + path, data=data, headers=headers, method=method)
        with opener.open(req, timeout=10) as response:
            return None if response.status == 204 else json.load(response)["data"]

    return request, headers


def employee_passwords(logins, fallback):
    if fallback:
        return [fallback] * len(logins)
    if DEMO_ACCESS.exists():
        accounts = json.loads(DEMO_ACCESS.read_text(encoding="utf-8")).get("accounts", {})
        found = [accounts.get(name) for name in logins]
        if all(found):
            return found
    return [getpass(f"演示员工 {name} 密码：") for name in logins]


def login(request, headers, account, password):
    session = request("/auth/login", dict(accountIdentifier=account, password=password))
    headers["Authorization"] = "Bearer " + session["accessToken"]
    return session["user"]["id"]


def paged(request, path):
    """Pages using the opaque cursor used by customers/activities/followups."""
    cursor = None
    while True:
        query = "limit=100" + ("&" + urlencode({"cursor": cursor}) if cursor else "")
        page = request(path + ("&" if "?" in path else "?") + query)
        yield from page["items"]
        cursor = page.get("nextCursor")
        if not cursor or not page["items"]:
            break


def contract_rows(request):
    """Contracts use numeric offset and return a bare array."""
    offset = 0
    while True:
        page = request(f"/crm/contracts?offset={offset}")
        yield from page
        if len(page) < 100:
            break
        offset += len(page)


def order_row(number, name, phone, address, today, index):
    return {
        "订单编号": number, "收货人": name, "手机号": phone, "收货地址": address,
        "交易单号": "TX-" + number, "快递公司": "顺丰速运", "快递单号": "SF" + number + "CN",
        "商品信息": "会员精选礼盒 × 1", "订单金额": "299.00", "实付金额": "269.00",
        "订单状态": "已完成", "下单时间": (today - timedelta(days=index * 6 + 2)).isoformat(),
        "支付状态": "已支付",
    }


def seed(request, employee_logins, today):
    employees = []
    for login_name in employee_logins:
        users = request("/admin/users?" + urlencode({"q": login_name, "limit": 100}))["items"]
        employee = next((user for user in users if user["loginName"] == login_name), None)
        if not employee or employee.get("status") == "DISABLED" or employee.get("employmentStatus") == "DEPARTED":
            raise ValueError(f"找不到可用的签约员工 {login_name}。")
        employees.append(employee)
    employee_ids = [employee["id"] for employee in employees]

    new_customers = []
    for row in customer_rows(today):
        matches = request("/crm/customers?" + urlencode({"keyword": row["sourceCustomerId"], "limit": 100}))["items"]
        current = next((item for item in matches if item["source"] == row["source"]
                        and item["sourceCustomerId"] == row["sourceCustomerId"]), None)
        if current is None:
            new_customers.append(row)
    if new_customers:
        request("/admin/crm/customer-imports", {"rows": new_customers})

    saved_contracts = set()
    for record in contract_rows(request):
        saved_contracts.add((record["employeeUserId"], record["title"]))
    added_contracts = 0
    for employee_index, title, start, end in CONTRACTS:
        if (employee_ids[employee_index], title) in saved_contracts:
            continue
        request("/crm/contracts", dict(employeeUserId=employee_ids[employee_index], title=title,
                                       startDate=(today + timedelta(days=start)).isoformat(),
                                       endDate=(today + timedelta(days=end)).isoformat()))
        added_contracts += 1
    return employee_ids, len(new_customers), added_contracts


def grant_contacts(request, employee_ids, today):
    assigned = 0
    for number, index in CUSTOMERS_INDEX.items():
        matches = request("/crm/customers?" + urlencode({"keyword": number, "limit": 100}))["items"]
        customer = next((item for item in matches if item.get("sourceCustomerId") == number), None)
        if customer is None:
            continue
        owner = employee_ids[(index - 2) % len(employee_ids)]
        current = request("/crm/customers/" + customer["id"] + "/contacts")
        contacts = current.get("items", [])
        target = next((contact for contact in contacts if contact["userId"] == owner), None)
        if target and set(FULL_GRANTS).issubset(target["visibleFields"]) and target.get("serviceInstruction"):
            continue
        if target is None:
            target = dict(userId=owner, visibleFields=[], ownerExpiresAt=(
                datetime.now(timezone.utc) + timedelta(days=365)).isoformat(timespec="seconds"))
            contacts.append(target)
        target["visibleFields"] = sorted(set(FULL_GRANTS).union(target["visibleFields"]))
        for contact in contacts:
            if not contact.get("serviceInstruction"):
                contact["serviceInstruction"] = "请及时登记客户跟进与活动记录。"
        request("/crm/customers/" + customer["id"] + "/contacts",
                dict(expectedVersion=current["version"], contacts=contacts), method="PATCH")
        assigned += 1
    return assigned


def seed_records(admin_request, sessions, employee_count, today):
    """sessions[employee_index] is (request, employee_id) for a logged-in employee."""
    by_number = {}
    for row in paged(admin_request, "/crm/customers"):
        if row.get("sourceCustomerId"):
            by_number[row["sourceCustomerId"]] = row

    def session_for(number):
        index = CUSTOMERS_INDEX[number]
        return sessions[(index - 2) % employee_count]

    added_orders = added_activities = added_followups = 0
    for index, group in enumerate(CUSTOMERS):
        number = group[1]
        customer = by_number.get(number)
        if customer is None:
            continue
        customer_id = customer["id"]

        detail = admin_request("/crm/customers/" + customer_id)
        existing = {record.get("订单编号") for record in detail.get("details", {}).get("mallRecords", [])}
        order = order_row("SO-2600" + str(index + 1), group[3], f"1380000{index + 1:04d}",
                          "示例市示例区示例路 " + str(index + 1) + " 号", today, index)
        if order["订单编号"] not in existing:
            details = dict(detail["details"])
            details["phone"] = order["手机号"]
            details["mallRecords"] = list(details.get("mallRecords", [])) + [order]
            admin_request("/crm/customers/" + customer_id, dict(
                expectedVersion=detail["version"], name=detail["name"],
                customerType=detail["customerType"], details=details), method="PATCH")
            added_orders += 1

    for number, activity_type, title, note, days_ago in ACTIVITIES:
        customer = by_number.get(number)
        if customer is None:
            continue
        customer_id = customer["id"]
        employee_request, employee_id = session_for(number)
        existing = list(paged(employee_request, "/crm/customers/" + customer_id + "/activities"))
        if any(row.get("title") == title for row in existing):
            continue
        employee_request("/crm/customers/" + customer_id + "/activities", dict(
            activityType=activity_type, title=title, occurredOn=(today - timedelta(days=days_ago)).isoformat(),
            note=note, executorUserId=employee_id))
        added_activities += 1

    for number, method, content, feedback, outcome, days_ago, next_days in FOLLOWUPS:
        customer = by_number.get(number)
        if customer is None:
            continue
        customer_id = customer["id"]
        employee_request, employee_id = session_for(number)
        existing = list(paged(employee_request, "/crm/customers/" + customer_id + "/followups"))
        if any(row.get("content") == content for row in existing):
            continue
        employee_request("/crm/customers/" + customer_id + "/followups", dict(
            requestId=str(uuid4()), occurredAt=(datetime.now(timezone.utc) - timedelta(days=days_ago)).isoformat(),
            method=method, content=content, feedback=feedback, outcome=outcome,
            nextContactAt=(datetime.now(timezone.utc) + timedelta(days=next_days)).isoformat(),
            executorUserId=employee_id))
        added_followups += 1
    return added_orders, added_activities, added_followups


def customer_rows(today):
    for index, (source, number, kind, name, contact, membership) in enumerate(CUSTOMERS, 2):
        details = {"email": number.lower() + "@example.com", "phone": f"000000{index:05d}",
                   "isMember": membership is not None}
        if contact:
            details["contactName"] = contact
        if membership:
            member_number, expiry = membership
            details.update(membershipNumber=member_number,
                           membershipExpiresOn=(today + timedelta(days=expiry)).isoformat())
        yield dict(rowNumber=index, name=name, source=source, sourceCustomerId=number,
                   customerType=kind, details=details)


def find_customer(request, row):
    matches = request("/crm/customers?" + urlencode({"keyword": row["sourceCustomerId"], "limit": 100}))["items"]
    return next((item for item in matches if item["source"] == row["source"]
                 and item["sourceCustomerId"] == row["sourceCustomerId"]), None)


def seed_relationships(request, customer_ids, today):
    events_path = "/admin/crm/internal-events"
    awards_path = "/admin/crm/member-awards"
    added_events, added_awards = 0, 0
    for title, days, location, guests in EVENTS:
        existing = request(events_path + "?" + urlencode({"keyword": title, "limit": 100}))["items"]
        if any(record["title"] == title for record in existing):
            continue
        request(events_path, dict(title=title, eventDate=(today + timedelta(days=days)).isoformat(),
                                  location=location, customerIds=[customer_ids[guest] for guest in guests]))
        added_events += 1

    for customer, days, kind, title, amount in AWARDS:
        month = (today + timedelta(days=days)).strftime("%Y-%m")
        customer_id = customer_ids[customer]
        query = urlencode(dict(customerId=customer_id, kind=kind, keyword=title, limit=100))
        if any(record["title"] == title for record in request(awards_path + "?" + query)["items"]):
            continue
        request(awards_path, dict(customerId=customer_id, month=month, kind=kind, title=title, valueAmount=amount))
        added_awards += 1
    return added_events, added_awards


def seed_contacts(request, customer_ids, employees, today):
    added = 0
    for reference, days, instruction in CONTACTS:
        customer_path = "/crm/customers/" + customer_ids[reference]
        customer = request(customer_path)
        owner = customer["ownerUserId"]
        contacts = request(customer_path + "/contacts")["items"]
        if owner not in employees or not any(
                item["userId"] == owner and "records:followups" in item["visibleFields"] for item in contacts):
            continue
        path = customer_path + "/contact-plans"
        existing = request(path + "?limit=100")["items"]
        if any(plan["instruction"] == instruction for plan in existing):
            continue
        local_time = timezone(timedelta(hours=8))
        due = datetime.combine(today + timedelta(days=days), time(14), tzinfo=local_time).isoformat()
        request(path, dict(executorUserId=owner, instruction=instruction, dueAt=due))
        added += 1
    return added

CUSTOMERS_INDEX = {group[1]: index for index, group in enumerate(CUSTOMERS, 2)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")
    parser.add_argument("--domain", required=True, help="演示企业域名")
    parser.add_argument("--admin", default="founder", help="具备管理权限的演示创始人登录名")
    parser.add_argument("--employees", nargs=2, required=True, metavar=("FIRST", "SECOND"),
                        help="两位现有演示员工的登录名")
    parser.add_argument("--employee-password", default=None,
                        help="演示员工密码；默认读取本机演示账号文件或交互输入")
    parser.add_argument("--as-of", type=date.fromisoformat, default=date.today(),
                        help="日期基准，默认运行电脑的当天")
    parser.add_argument("--skip-records", action="store_true", help="仅导入客户与合同，不造记录")
    args = parser.parse_args()
    if args.employees[0] == args.employees[1]:
        parser.error("请选择两个不同的演示员工账号。")
    try:
        admin_request, admin_headers = local_api(args.base_url)
        admin_session = admin_request("/auth/login", dict(accountIdentifier=f"{args.admin}@{args.domain}",
                                                           password=getpass("演示管理员密码：")))
        admin_headers["Authorization"] = "Bearer " + admin_session["accessToken"]
        enterprise = admin_request("/admin/enterprise")
        if enterprise["loginDomain"] != args.domain:
            raise ValueError("当前登录企业与指定的演示企业不一致。")

        employee_ids, customers, contracts = seed(admin_request, args.employees, args.as_of)
        if args.skip_records:
            print(f"新增 {customers} 条客户档案、{contracts} 份劳动合同。")
            return

        assigned = grant_contacts(admin_request, employee_ids, args.as_of)
        passwords = employee_passwords(args.employees, args.employee_password)
        sessions = []
        for login_name, password in zip(args.employees, passwords):
            request, headers = local_api(args.base_url)
            employee_id = login(request, headers, f"{login_name}@{args.domain}", password)
            sessions.append((request, employee_id))
        orders, activities, followups = seed_records(admin_request, sessions, len(sessions), args.as_of)
        customer_ids = {row["sourceCustomerId"]: find_customer(admin_request, row)["id"]
                        for row in customer_rows(args.as_of)}
        events, awards = seed_relationships(admin_request, customer_ids, args.as_of)
        plans = seed_contacts(admin_request, customer_ids, employee_ids, args.as_of)
        print(f"新增 {customers} 条客户档案、{contracts} 份劳动合同，补齐 {assigned} 条联系人授权；"
              f"新增 {orders} 条商城订单、{activities} 条活动记录、{followups} 条跟进记录；"
              f"新增 {events} 场内部活动、{awards} 条赠礼与中奖和 {plans} 条线下联系安排。")
    except (ValueError, URLError) as error:
        parser.exit(1, f"初始化失败：{error}\n")


if __name__ == "__main__":
    main()
