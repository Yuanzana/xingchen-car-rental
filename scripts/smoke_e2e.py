"""端到端冒烟：登录 → 充值 → 搜车 → 试算 → 下单 → 重复下单(应失败) → 支付 → 取消 → 余额归还

用法：
    python scripts/smoke_e2e.py
    BASE_URL=http://localhost:8080 python scripts/smoke_e2e.py

前置：MySQL 已导入 sql/schema.sql，后端已启动，账号 user/123456 可登录。
"""
import json
import os
import sys
import urllib.error
import urllib.request
from datetime import date, timedelta

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
USERNAME = os.environ.get("SMOKE_USER", "user")
PASSWORD = os.environ.get("SMOKE_PASSWORD", "123456")

passed, failed = [], []


def check(name: str, ok: bool, detail: str = "") -> None:
    (passed if ok else failed).append(name)
    print(f"{'PASS' if ok else 'FAIL'}  {name}" + (f"  | {detail}" if detail else ""))


def call(method: str, path: str, body=None, token: str | None = None) -> dict:
    data = json.dumps(body, ensure_ascii=False).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        return json.loads(exc.read().decode("utf-8"))


def main() -> int:
    login = call("POST", "/api/auth/login", {"username": USERNAME, "password": PASSWORD})
    check("登录", login.get("code") == 0, login.get("msg", ""))
    if login.get("code") != 0:
        return 1
    token = login["data"]["token"]

    call("POST", "/api/wallet/recharge", {"amount": 5000}, token)
    wallet = call("GET", "/api/wallet", token=token)
    check("充值后余额 ≥ 5000", float(wallet["data"]["balance"]) >= 5000, f"balance={wallet['data']['balance']}")

    cars = call("GET", "/api/cars?cityCode=310100&page=1&size=5", token=token)
    records = (cars.get("data") or {}).get("records") or []
    check("车辆列表非空", cars.get("code") == 0 and len(records) > 0,
          f"total={(cars.get('data') or {}).get('total')} msg={cars.get('msg')}")
    if not records:
        return 1
    car = records[0]
    car_id = car["id"]

    start = (date.today() + timedelta(days=20)).isoformat()
    end = (date.today() + timedelta(days=22)).isoformat()
    payload = {"carId": car_id, "startTime": f"{start}T10:00:00", "endTime": f"{end}T10:00:00"}

    preview = call("POST", "/api/orders/preview", payload, token)
    check("试算返回金额", preview.get("code") == 0 and float(preview["data"]["totalAmount"]) > 0,
          f"total={preview.get('data', {}).get('totalAmount')} days={preview.get('data', {}).get('days')}")

    created = call("POST", "/api/orders", payload, token)
    check("下单成功", created.get("code") == 0, created.get("msg", ""))
    if created.get("code") != 0:
        return 1
    order = created["data"]
    order_no = order["orderNo"]

    dup = call("POST", "/api/orders", payload, token)
    check("同档期重复下单被拒（防超卖）", dup.get("code") != 0, dup.get("msg", ""))

    paid = call("POST", f"/api/orders/{order_no}/pay", {"payType": 1}, token)
    check("支付成功并进入待取车", paid.get("code") == 0 and paid["data"]["status"] == 20,
          f"status={paid.get('data', {}).get('status')}")

    detail = call("GET", f"/api/orders/{order_no}", token=token)
    timeline = detail["data"].get("timeline", [])
    check("状态时间线有 2 条以上", len(timeline) >= 2, f"timeline={len(timeline)}")

    wallet_after_pay = call("GET", "/api/wallet", token=token)
    check("支付后押金被冻结", float(wallet_after_pay["data"]["frozen"]) > 0,
          f"frozen={wallet_after_pay['data']['frozen']}")

    canceled = call("PUT", f"/api/orders/{order_no}/cancel", {"reason": "冒烟测试"}, token)
    check("取消并退款完成", canceled.get("code") == 0 and canceled["data"]["status"] == 80,
          f"status={canceled.get('data', {}).get('status')}")

    wallet_final = call("GET", "/api/wallet", token=token)
    check("押金已解冻", float(wallet_final["data"]["frozen"]) == 0, f"frozen={wallet_final['data']['frozen']}")

    again = call("POST", "/api/orders", payload, token)
    check("取消后档期已释放，可再次下单", again.get("code") == 0, again.get("msg", ""))
    if again.get("code") == 0:
        call("PUT", f"/api/orders/{again['data']['orderNo']}/cancel", {"reason": "清理"}, token)

    print(f"\n结果：{len(passed)} passed, {len(failed)} failed")
    if failed:
        print("失败项：" + ", ".join(failed))
    return 0 if not failed else 1


if __name__ == "__main__":
    sys.exit(main())
