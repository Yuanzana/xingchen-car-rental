"""全量联调：租客下单 → 合同 → 车商取车/还车 → 评价 → 收藏/预约/推荐 → 管理端看板。

用法（后端已启动）：
    python scripts/smoke_full.py
    BASE_URL=http://localhost:8080 python scripts/smoke_full.py
"""
import json
import os
import sys
import urllib.error
import urllib.request
from datetime import date, datetime, timedelta

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
CAR_ID = int(os.environ.get("SMOKE_CAR_ID", "2"))
passed, failed = [], []


def check(name, ok, detail=""):
    (passed if ok else failed).append(name)
    print(f"{'PASS' if ok else 'FAIL'}  {name}" + (f"  | {detail}" if detail else ""))


def call(method, path, body=None, token=None):
    data = json.dumps(body, ensure_ascii=False).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        return json.loads(exc.read().decode("utf-8"))


def login(username):
    res = call("POST", "/api/auth/login", {"username": username, "password": "123456"})
    check(f"登录 {username}", res.get("code") == 0, res.get("msg", ""))
    return res["data"]["token"] if res.get("code") == 0 else None


def main():
    user = login("user")
    merchant = login("merchant")
    admin = login("admin")
    if not all([user, merchant, admin]):
        return 1

    call("POST", "/api/wallet/recharge", {"amount": 6000}, user)

    start = (date.today() + timedelta(days=45)).isoformat()
    end = (date.today() + timedelta(days=47)).isoformat()
    payload = {"carId": CAR_ID, "startTime": f"{start}T10:00:00", "endTime": f"{end}T10:00:00"}

    preview = call("POST", "/api/orders/preview", payload, user)
    check("试算", preview.get("code") == 0 and float(preview["data"]["totalAmount"]) > 0,
          f"total={preview.get('data', {}).get('totalAmount')}")

    created = call("POST", "/api/orders", payload, user)
    check("下单", created.get("code") == 0, created.get("msg", ""))
    if created.get("code") != 0:
        return 1
    order_no = created["data"]["orderNo"]

    contract = call("GET", f"/api/orders/{order_no}/contract", token=user)
    check("生成合同", contract.get("code") == 0 and contract["data"].get("content"),
          f"no={contract.get('data', {}).get('contractNo')}")
    signed = call("POST", f"/api/orders/{order_no}/contract/sign", {"signName": "测试租客"}, user)
    check("签署合同", signed.get("code") == 0 and signed["data"].get("status") == 1,
          f"status={signed.get('data', {}).get('status')}")

    paid = call("POST", f"/api/orders/{order_no}/pay", {"payType": 1}, user)
    check("支付", paid.get("code") == 0 and paid["data"]["status"] == 20,
          f"status={paid.get('data', {}).get('status')}")

    dash = call("GET", "/api/merchant/dashboard", token=merchant)
    check("车商工作台", dash.get("code") == 0 and dash["data"].get("cars") is not None,
          f"carCount={dash.get('data', {}).get('cars', {}).get('carCount')}")
    orders = call("GET", "/api/merchant/orders?page=1&size=20", token=merchant)
    check("车商订单列表", orders.get("code") == 0, f"total={orders.get('data', {}).get('total')}")
    mine = [o for o in orders.get("data", {}).get("records", []) if o.get("orderNo") == order_no]
    check("车商能看到本单", len(mine) == 1)

    pickup = call("PUT", f"/api/merchant/orders/{order_no}/pickup", {"mileage": 30000}, merchant)
    check("取车核销", pickup.get("code") == 0 and pickup["data"]["status"] == 30,
          f"status={pickup.get('data', {}).get('status')}")
    returned = call("PUT", f"/api/merchant/orders/{order_no}/return",
                    {"returnMileage": 30210, "remark": "车况良好"}, merchant)
    check("还车验车", returned.get("code") == 0 and returned["data"]["status"] == 50,
          f"status={returned.get('data', {}).get('status')}")

    detail = call("GET", f"/api/orders/{order_no}", token=user)
    timeline = detail.get("data", {}).get("timeline", [])
    check("订单时间线完整", detail.get("code") == 0 and len(timeline) >= 5, f"timeline={len(timeline)}")
    wallet = call("GET", "/api/wallet", token=user)
    check("还车后押金解冻", float(wallet["data"]["frozen"]) == 0,
          f"frozen={wallet['data']['frozen']}")

    review = call("POST", f"/api/orders/{order_no}/review",
                  {"score": 5, "content": "车况很好，取还车顺畅"}, user)
    check("提交评价", review.get("code") == 0, review.get("msg", ""))
    # 评价挂在本次下单的车辆上，列表要查同一辆车（之前写死查 1 号车，total 恒为 0）
    reviews = call("GET", f"/api/cars/{CAR_ID}/reviews?page=1&size=5", token=user)
    check("车辆评价列表", reviews.get("code") == 0 and reviews["data"]["total"] >= 1,
          f"total={reviews.get('data', {}).get('total')}")

    fav = call("POST", "/api/favorites/1", token=user)
    check("收藏切换", fav.get("code") == 0, f"favorited={fav.get('data', {}).get('favorited')}")
    fav_list = call("GET", "/api/favorites", token=user)
    check("收藏列表", fav_list.get("code") == 0)
    rec = call("GET", "/api/recommend/home?cityCode=310100&limit=4", token=user)
    check("协同过滤推荐", rec.get("code") == 0 and isinstance(rec.get("data"), list),
          f"size={len(rec.get('data') or [])}")
    similar = call("GET", "/api/cars/1/similar?limit=3", token=user)
    check("相似车辆", similar.get("code") == 0, f"size={len(similar.get('data') or [])}")

    # 清理历史待确认预约，避免同一时段冲突
    for old in call("GET", "/api/appointments/my", token=user).get("data") or []:
        if old.get("status") in (0, 1):
            call("PUT", f"/api/appointments/{old['id']}/cancel", {}, user)

    appoint_time = (datetime.now() + timedelta(days=3)).replace(hour=10, minute=0, second=0).isoformat()
    appt = call("POST", "/api/appointments",
                {"carId": CAR_ID, "appointTime": appoint_time, "type": 1, "remark": "看车"}, user)
    check("创建预约", appt.get("code") == 0, appt.get("msg", ""))
    appt_id = appt.get("data", {}).get("id")
    if appt_id:
        cancel = call("PUT", f"/api/appointments/{appt_id}/cancel", {}, user)
        check("取消预约", cancel.get("code") == 0, cancel.get("msg", ""))

    overview = call("GET", "/api/admin/dashboard/overview", token=admin)
    check("管理端概览", overview.get("code") == 0 and overview["data"].get("userCount", 0) >= 3,
          f"userCount={overview.get('data', {}).get('userCount')}")
    trend = call("GET", "/api/admin/dashboard/trend?days=30", token=admin)
    check("订单趋势", trend.get("code") == 0 and isinstance(trend.get("data"), list))
    ai_dash = call("GET", "/api/admin/dashboard/ai", token=admin)
    check("AI 看板", ai_dash.get("code") == 0 and "summary" in ai_dash.get("data", {}))
    merchants = call("GET", "/api/admin/merchants?page=1&size=10", token=admin)
    check("车商审核列表", merchants.get("code") == 0, f"total={merchants.get('data', {}).get('total')}")
    admin_cars = call("GET", "/api/admin/cars?page=1&size=10", token=admin)
    check("车辆审核列表", admin_cars.get("code") == 0, f"total={admin_cars.get('data', {}).get('total')}")
    users = call("GET", "/api/admin/users?page=1&size=10", token=admin)
    check("用户管理列表", users.get("code") == 0, f"total={users.get('data', {}).get('total')}")
    admin_orders = call("GET", "/api/admin/orders?page=1&size=10", token=admin)
    check("订单监管列表", admin_orders.get("code") == 0, f"total={admin_orders.get('data', {}).get('total')}")
    kb = call("GET", "/api/admin/kb/docs", token=admin)
    # data 是分页对象 {records,total,...}，条数应读 total 而不是字典的键数
    check("知识库文档列表", kb.get("code") == 0, f"docs={kb.get('data', {}).get('total')}")
    stores = call("GET", "/api/admin/stores", token=admin)
    check("网点列表", stores.get("code") == 0, f"stores={stores.get('data', {}).get('total')}")
    cfg = call("GET", "/api/admin/config", token=admin)
    check("系统配置", cfg.get("code") == 0, f"items={len(cfg.get('data') or [])}")

    print(f"\n结果：{len(passed)} passed, {len(failed)} failed")
    if failed:
        print("失败项：" + ", ".join(failed))
    return 0 if not failed else 1


if __name__ == "__main__":
    sys.exit(main())
