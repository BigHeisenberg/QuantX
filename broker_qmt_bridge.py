#!/usr/bin/env python3
"""
miniQMT 桥接脚本 —— 由 Java QmtBroker 通过子进程启动。

协议（JSON 行）：
  Java -> Python: {"cmd":"place_order","symbol":"600519","action":"BUY","volume":100,"price":0,"order_type":"MARKET"}
  Python -> Java: {"code":0,"data":{"order_id":"xxx"}}

支持命令：
  place_order / query_account / query_position / ping

依赖：xtquant (miniQMT 官方 Python 包)。未安装时进入"模拟模式"，仅回包。
"""
import sys
import json
import os

# ---------- miniQMT 导入（可选）----------
try:
    from xtquant import xttype, xtdata, xttype
    from xtquant.xttrader import XtQuantTrader
    from xtquant.xttype import StockAccount
    HAS_XT = True
except Exception as e:
    HAS_XT = False
    print(json.dumps({"code": 1, "msg": f"xtquant 未导入: {e}"}), flush=True)


class QmtBridge:
    def __init__(self):
        self.trader = None
        self.account_id = os.environ.get("QMT_ACCOUNT_ID", "")
        self.path = os.environ.get("QMT_PATH", "D:\\国金QMT\\userdata_mini")
        if HAS_XT and self.account_id:
            try:
                self.trader = XtQuantTrader(self.path, int(os.environ.get("QMT_SESSION", "10000")))
                self.trader.start()
                self.trader.subscribe(StockAccount(self.account_id))
            except Exception as e:
                print(json.dumps({"code": 2, "msg": f" trader 启动失败: {e}"}), flush=True)
                self.trader = None

    def handle(self, cmd):
        c = cmd.get("cmd")
        if c == "ping":
            return {"code": 0, "data": {"status": "alive", "xt": HAS_XT}}
        if c == "place_order":
            return self.place_order(cmd)
        if c == "query_account":
            return self.query_account()
        if c == "query_position":
            return self.query_position(cmd.get("symbol", ""))
        return {"code": 99, "msg": f"unknown cmd: {c}"}

    def place_order(self, cmd):
        symbol = cmd.get("symbol", "")
        action = cmd.get("action", "BUY")
        volume = int(cmd.get("volume", 0))
        price = float(cmd.get("price", 0) or 0)
        order_type = cmd.get("order_type", "MARKET")
        if not HAS_XT or self.trader is None:
            return {"code": 0, "data": {"order_id": f"MOCK-{symbol}-{volume}"}, "mock": True}
        try:
            if action == "BUY":
                oid = self.trader.order_stock(self.account_id, symbol, xttype.STOCK_BUY, volume,
                                             xttype.FIX_PRICE if price > 0 else xttype.LATEST_PRICE,
                                             price if price > 0 else 0)
            else:
                oid = self.trader.order_stock(self.account_id, symbol, xttype.STOCK_SELL, volume,
                                             xttype.FIX_PRICE if price > 0 else xttype.LATEST_PRICE,
                                             price if price > 0 else 0)
            return {"code": 0, "data": {"order_id": str(oid)}}
        except Exception as e:
            return {"code": 3, "msg": str(e)}

    def query_account(self):
        if not HAS_XT or self.trader is None:
            return {"code": 0, "data": {"total_asset": 1000000, "cash": 1000000, "market_value": 0}, "mock": True}
        try:
            acc = self.trader.query_stock_trade(self.account_id)
            return {"code": 0, "data": {"total_asset": acc.total_asset, "cash": acc.cash, "market_value": acc.market_value}}
        except Exception as e:
            return {"code": 4, "msg": str(e)}

    def query_position(self, symbol):
        if not HAS_XT or self.trader is None:
            return {"code": 0, "data": {"volume": 0, "avg_cost": 0, "price": 0, "market_value": 0, "pnl": 0}, "mock": True}
        try:
            pos = self.trader.query_stock_position(self.account_id, symbol)
            mv = (pos.close_price if hasattr(pos, "close_price") else 0) * pos.volume
            return {"code": 0, "data": {"volume": pos.volume, "avg_cost": pos.avg_cost,
                                       "price": getattr(pos, "close_price", 0),
                                       "market_value": mv, "pnl": mv - pos.avg_cost * pos.volume}}
        except Exception as e:
            return {"code": 5, "msg": str(e)}


def main():
    bridge = QmtBridge()
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            cmd = json.loads(line)
        except json.JSONDecodeError:
            print(json.dumps({"code": 6, "msg": "bad json"}), flush=True)
            continue
        resp = bridge.handle(cmd)
        print(json.dumps(resp, ensure_ascii=False), flush=True)


if __name__ == "__main__":
    main()
