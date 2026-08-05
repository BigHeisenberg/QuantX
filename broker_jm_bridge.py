#!/usr/bin/env python3
"""
掘金量化（MyMiner）桥接脚本 —— 由 Java JoinQuantBroker 通过子进程启动。

协议（JSON 行）：
  Java -> Python: {"cmd":"place_order","symbol":"600519","action":"BUY","volume":100,"price":0,"order_type":"MARKET"}
  Python -> Java: {"code":0,"data":{"order_id":"xxx"}}

支持命令：
  place_order / query_account / query_position / ping

依赖：掘金 SDK（pip install gm）。未安装时进入模拟模式。
环境变量：JM_TOKEN / JM_ACCOUNT / JM_MODE（backtest/simulation/live）
"""
import sys
import json
import os

# ---------- 掘金 SDK 导入（可选）----------
try:
    import gm.api as gm
    HAS_GM = True
except Exception as e:
    HAS_GM = False
    print(json.dumps({"code": 1, "msg": f"gm 未导入: {e}"}), flush=True)


class JoinQuantBridge:
    def __init__(self):
        self.token = os.environ.get("JM_TOKEN", "")
        self.account = os.environ.get("JM_ACCOUNT", "")
        self.mode = os.environ.get("JM_MODE", "simulation")
        self.initialized = False
        if HAS_GM and self.token:
            try:
                gm.set_token(self.token)
                # 验证连通性
                gm.accounts()
                self.initialized = True
            except Exception as e:
                print(json.dumps({"code": 2, "msg": f"gm 初始化失败: {e}"}), flush=True)

    def handle(self, cmd):
        c = cmd.get("cmd")
        if c == "ping":
            return {"code": 0, "data": {"status": "alive", "gm": HAS_GM, "init": self.initialized}}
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
        if not HAS_GM or not self.initialized:
            return {"code": 0, "data": {"order_id": f"MOCK-JM-{symbol}-{volume}"}, "mock": True}
        try:
            # 掘金 symbol 格式：SHSE.600519 / SZSE.000001
            if "." not in symbol:
                prefix = "SHSE" if symbol.startswith("6") else "SZSE"
                jm_symbol = f"{prefix}.{symbol}"
            else:
                jm_symbol = symbol
            order_action = gm.ORDER_BUY if action == "BUY" else gm.ORDER_SELL
            order_type = gm.ORDER_LIMIT if price > 0 else gm.ORDER_MARKET
            if price > 0:
                order = gm.order_volume(symbol=jm_symbol, volume=volume, side=order_action,
                                       order_type=order_type, price=price)
            else:
                order = gm.order_volume(symbol=jm_symbol, volume=volume, side=order_action,
                                       order_type=order_type)
            return {"code": 0, "data": {"order_id": str(order)}}
        except Exception as e:
            return {"code": 3, "msg": str(e)}

    def query_account(self):
        if not HAS_GM or not self.initialized:
            return {"code": 0, "data": {"total_asset": 1000000, "cash": 1000000, "market_value": 0}, "mock": True}
        try:
            acc = gm.accounts()
            return {"code": 0, "data": {"total_asset": acc.total_asset, "cash": acc.cash, "market_value": acc.market_value}}
        except Exception as e:
            return {"code": 4, "msg": str(e)}

    def query_position(self, symbol):
        if not HAS_GM or not self.initialized:
            return {"code": 0, "data": {"volume": 0, "avg_cost": 0, "price": 0, "market_value": 0, "pnl": 0}, "mock": True}
        try:
            pos = gm.position(symbol)
            mv = pos.price * pos.volume
            return {"code": 0, "data": {"volume": pos.volume, "avg_cost": pos.avg_cost, "price": pos.price,
                                       "market_value": mv, "pnl": mv - pos.avg_cost * pos.volume}}
        except Exception as e:
            return {"code": 5, "msg": str(e)}


def main():
    bridge = JoinQuantBridge()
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
