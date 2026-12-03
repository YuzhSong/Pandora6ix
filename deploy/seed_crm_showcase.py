"""Populate a local showcase enterprise through the shared CRM API."""
import argparse
from datetime import date, timedelta
from getpass import getpass
import json
from urllib.error import URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener


# Source, source ID, customer type, display name, contact, membership or None.
CUSTOMERS = (
    ("MALL", "MALL-24081", "PERSONAL", "林知夏", None, ("MEM-24081", "金卡会员", "ACTIVE", 270)),
    ("MALL", "MALL-24116", "PERSONAL", "许闻溪", None, ("MEM-24116", "银卡会员", "EXPIRED", -25)),
    ("MALL", "MALL-24227", "PERSONAL", "陈书禾", None, None),
    ("MALL", "MALL-24302", "PERSONAL", "沈南乔", None, ("MEM-24302", "普通会员", "SUSPENDED", 104)),
    ("TICKETING", "TK-25137", "PERSONAL", "周予安", None, ("YEAR-25137", "演出年卡", "ACTIVE", 182)),
    ("TICKETING", "TK-25202", "PERSONAL", "顾清禾", None, ("YEAR-25202", "演出年卡", "EXPIRED", -46)),
    ("TICKETING", "TK-25280", "PERSONAL", "方亦舟", None, None),
    ("OFFLINE", "EV-26083", "ENTERPRISE", "青屿创意工作室", "唐小满", None),
    ("OFFLINE", "EV-26108", "ENTERPRISE", "云桥商业策划有限公司", "程星晚", None),
    ("OFFLINE", "EV-26115", "ENTERPRISE", "和野文化交流中心", "邵明川", None),
    ("OFFLINE", "EV-26137", "PERSONAL", "叶知遥", None, None),
    ("OTHER", "BD-26012", "ENTERPRISE", "澄石品牌顾问有限公司", "卢静宜", None),
)

# Employee position, title, start and end days relative to the business date.
CONTRACTS = (
    (0, "第一期固定期限劳动合同", -730, -366),
    (0, "第二期固定期限劳动合同", -365, 18),
    (0, "第三期固定期限劳动合同", 29, 383),
    (1, "初次签订固定期限劳动合同", -730, -366),
    (1, "续签固定期限劳动合同", -365, 120),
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
        details = {"email": number.lower() + "@example.com"}
        if contact:
            details["contactName"] = contact
        if membership:
            member_number, tier, status, expiry = membership
            details.update(membershipNumber=member_number, membershipTier=tier, membershipStatus=status,
                           membershipExpiresOn=(today + timedelta(days=expiry)).isoformat())
        yield dict(rowNumber=index, name=name, source=source, sourceCustomerId=number,
                   customerType=kind, details=details)


def seed(request, employee_logins, today):
    employees = []
    for login in employee_logins:
        users = request("/admin/users?" + urlencode({"q": login, "limit": 100}))["items"]
        employee = next((user for user in users if user["loginName"] == login), None)
        if not employee or employee.get("status") == "DISABLED" or employee.get("employmentStatus") == "DEPARTED":
            raise ValueError(f"找不到可用的签约员工 {login}。")
        employees.append(employee["id"])

    new_customers, unassigned_customers = [], []
    for row in customer_rows(today):
        owner = employees[(row["rowNumber"] - 2) % len(employees)]
        matches = request("/crm/customers?" + urlencode({"keyword": row["sourceCustomerId"], "limit": 100}))["items"]
        current = next((item for item in matches if item["source"] == row["source"]
                        and item["sourceCustomerId"] == row["sourceCustomerId"]), None)
        if current is None:
            new_customers.append({**row, "ownerUserId": owner})
        elif current["ownerUserId"] is None:
            unassigned_customers.append((current, owner))

    saved_contracts = set()
    offset = 0
    while True:
        page = request(f"/crm/contracts?offset={offset}")
        saved_contracts.update((record["employeeUserId"], record["title"]) for record in page)
        if len(page) < 100:
            break
        offset += len(page)

    if new_customers:
        request("/admin/crm/customer-imports", {"rows": new_customers})
    for current, owner in unassigned_customers:
        request("/crm/customers/" + current["id"] + "/owner", dict(ownerUserId=owner, expectedVersion=current["version"]),
                method="PATCH")

    added_contracts = 0
    for employee_index, title, start, end in CONTRACTS:
        employee = employees[employee_index]
        if (employee, title) in saved_contracts:
            continue
        request("/crm/contracts", dict(employeeUserId=employee, title=title,
                                       startDate=(today + timedelta(days=start)).isoformat(),
                                       endDate=(today + timedelta(days=end)).isoformat()))
        added_contracts += 1
    return len(new_customers), len(unassigned_customers), added_contracts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")
    parser.add_argument("--domain", required=True, help="演示企业域名")
    parser.add_argument("--admin", default="admin", help="演示管理员登录名")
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
                                              password=getpass("演示管理员密码：")))
        headers["Authorization"] = "Bearer " + session["accessToken"]
        enterprise = request("/admin/enterprise")
        if enterprise["loginDomain"] != args.domain:
            raise ValueError("当前登录企业与指定的演示企业不一致。")
        customers, assigned, contracts = seed(request, args.employees, args.as_of)
        print(f"新增 {customers} 条客户档案、{contracts} 份劳动合同，补分配 {assigned} 条已有客户档案。")
    except (ValueError, URLError) as error:
        parser.exit(1, f"初始化失败：{error}\n")


if __name__ == "__main__":
    main()
