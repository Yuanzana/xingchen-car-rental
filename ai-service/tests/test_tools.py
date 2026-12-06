import pytest

from app.tools import TOOLS, _clean, get_my_orders, query_available_cars


def test_工具清单与文档一致() -> None:
    names = {t.name for t in TOOLS}
    assert names == {
        "query_available_cars",
        "get_car_detail",
        "get_my_orders",
        "get_order_detail",
        "get_wallet",
        "search_policy",
    }


@pytest.mark.parametrize("tool", [query_available_cars, get_my_orders])
def test_入参里没有_user_id(tool) -> None:
    """身份必须由内部 JWT 注入，模型不能传 user_id"""
    schema = tool.args_schema.model_json_schema()
    assert "user_id" not in schema["properties"]


def test_查询空参被裁剪() -> None:
    assert _clean({"cityCode": "", "seats": 0, "maxPrice": None, "keyword": "宝马"}) == {"keyword": "宝马"}
    assert _clean(None) == {}


def test_工具描述包含触发场景() -> None:
    assert "订单" in get_my_orders.description
    assert "可租车辆" in query_available_cars.description
