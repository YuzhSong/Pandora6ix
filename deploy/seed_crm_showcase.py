"""Populate a local showcase enterprise through the shared CRM API."""
import argparse
from datetime import date, datetime, time, timedelta, timezone
from getpass import getpass
import json
from urllib.error import URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener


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
        if owner not in employees or "records:followups" not in customer["visibleFields"]:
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


def seed(request, employee_logins, today):
    employees = []
    for login in employee_logins:
        users = request("/admin/users?" + urlencode({"q": login, "limit": 100}))["items"]
        employee = next((user for user in users if user["loginName"] == login), None)
        if not employee or employee.get("status") == "DISABLED" or employee.get("employmentStatus") == "DEPARTED":
            raise ValueError(f"找不到可用的服务员工 {login}。")
        employees.append(employee["id"])

    rows = list(customer_rows(today))
    new_customers = [row for row in rows if find_customer(request, row) is None]
    if new_customers:
        request("/admin/crm/customer-imports", {"rows": new_customers})

    customer_ids, assigned = {}, 0
    owner_expires = (datetime.now(timezone.utc) + timedelta(days=90)).isoformat(timespec="seconds")
    for index, row in enumerate(rows):
        current = find_customer(request, row)
        if current is None:
            raise ValueError(f"找不到演示客户 {row['sourceCustomerId']}。")
        customer_ids[row["sourceCustomerId"]] = current["id"]
        if current["ownerUserId"] is None:
            owner = employees[index % len(employees)]
            request("/crm/customers/" + current["id"] + "/owner",
                    dict(ownerUserId=owner, expectedVersion=current["version"], ownerExpiresAt=owner_expires,
                         visibleFields=["phone", "contactName", "records:followups"]), method="PATCH")
            assigned += 1

    events, awards = seed_relationships(request, customer_ids, today)
    return len(new_customers), assigned, events, awards, seed_contacts(request, customer_ids, employees, today)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")
    parser.add_argument("--domain", required=True, help="演示企业域名")
    parser.add_argument("--admin", default="founder", help="具备管理权限的演示创始人登录名")
    parser.add_argument("--employees", nargs=2, required=True, metavar=("FIRST", "SECOND"),
                        help="两位现有演示员工的登录名")
    parser.add_argument("--as-of", type=date.fromisoformat, default=date.today(),
                        help="日期基准，默认运行电脑的当天")
    args = parser.parse_args()
    if args.employees[0] == args.employees[1]:
        parser.error("请选择两个不同的演示员工账号。")
    try:
        request, headers = local_api(args.base_url)
        session = request("/auth/login", dict(accountIdentifier=f"{args.admin}@{args.domain}",
                                              password=getpass("演示创始人密码：")))
        headers["Authorization"] = "Bearer " + session["accessToken"]
        enterprise = request("/admin/enterprise")
        if enterprise["loginDomain"] != args.domain:
            raise ValueError("当前登录企业与指定的演示企业不一致。")
        customers, assigned, events, awards, contacts = seed(request, args.employees, args.as_of)
        print(f"新增 {customers} 条客户档案、{events} 场内部活动和 {awards} 条赠礼与中奖记录和 {contacts} 条线下联系安排。"
              f"已为 {assigned} 条客户档案分配负责人。")
    except (ValueError, URLError) as error:
        parser.exit(1, f"初始化失败：{error}\n")


if __name__ == "__main__":
    main()
