-- ============================================================
--  A-share quantitative trading system — MySQL 8 schema
--  charset: utf8mb4   engine: InnoDB
-- ============================================================
CREATE DATABASE IF NOT EXISTS quant DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE quant;

-- 股票基础信息
CREATE TABLE IF NOT EXISTS t_stock (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  symbol VARCHAR(20) NOT NULL COMMENT '代码 600519',
  exchange VARCHAR(10) NOT NULL COMMENT 'SH/SZ/BJ',
  name VARCHAR(50),
  industry VARCHAR(50),
  index_code VARCHAR(20) COMMENT 'hs300 / zz500 / zz1000',
  list_date DATE,
  delist_date DATE,
  status TINYINT DEFAULT 1 COMMENT '1正常 0退市',
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sym_ex (symbol, exchange),
  KEY idx_index (index_code)
) ENGINE=InnoDB COMMENT='股票基础信息';

-- 日K线（后复权）
CREATE TABLE IF NOT EXISTS t_daily_bar (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  symbol VARCHAR(20) NOT NULL,
  trade_date DATE NOT NULL,
  open DECIMAL(12,4),
  high DECIMAL(12,4),
  low DECIMAL(12,4),
  close DECIMAL(12,4),
  volume BIGINT,
  amount DECIMAL(18,2),
  pct_chg DECIMAL(8,4),
  adj_factor DECIMAL(12,6) DEFAULT 1.0,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sym_date (symbol, trade_date),
  KEY idx_date (trade_date)
) ENGINE=InnoDB COMMENT='日K线（后复权）';

-- 复权因子变更日志（可选，用于审计）
CREATE TABLE IF NOT EXISTS t_adj_factor (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  symbol VARCHAR(20) NOT NULL,
  trade_date DATE NOT NULL,
  adj_factor DECIMAL(12,6),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sym_date (symbol, trade_date)
) ENGINE=InnoDB COMMENT='复权因子';

-- 因子值（宽表）
CREATE TABLE IF NOT EXISTS t_factor (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  symbol VARCHAR(20) NOT NULL,
  trade_date DATE NOT NULL,
  factor_name VARCHAR(50) NOT NULL,
  factor_value DECIMAL(18,6),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sym_date_factor (symbol, trade_date, factor_name),
  KEY idx_factor (factor_name, trade_date)
) ENGINE=InnoDB COMMENT='因子值宽表';

-- 信号
CREATE TABLE IF NOT EXISTS t_signal (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  symbol VARCHAR(20) NOT NULL,
  trade_date DATE NOT NULL,
  signal_type TINYINT NOT NULL COMMENT '1买入 -1卖出 0持有',
  score DECIMAL(8,4),
  reason VARCHAR(500),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sym_date (symbol, trade_date)
) ENGINE=InnoDB COMMENT='策略信号';

-- 回测主表
CREATE TABLE IF NOT EXISTS t_backtest (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  bt_name VARCHAR(100) NOT NULL,
  start_date DATE,
  end_date DATE,
  initial_capital DECIMAL(18,2),
  final_capital DECIMAL(18,2),
  annual_return DECIMAL(8,4),
  max_drawdown DECIMAL(8,4),
  sharpe DECIMAL(8,4),
  calmar DECIMAL(8,4),
  win_rate DECIMAL(8,4),
  profit_loss_ratio DECIMAL(8,4),
  -- 过拟合检验指标
  oos_annual_return DECIMAL(8,4) COMMENT 'Walk-Forward OOS 平均年化',
  oos_sharpe DECIMAL(8,4) COMMENT 'Walk-Forward OOS 夏普',
  oos_win_rate DECIMAL(8,4) COMMENT 'Walk-Forward OOS 胜率',
  walk_forward_windows INT COMMENT 'Walk-Forward 窗口数',
  mc_mean_return DECIMAL(8,4) COMMENT '蒙特卡洛平均年化',
  mc_conf_low DECIMAL(8,4) COMMENT '蒙特卡洛 95%%置信下界',
  mc_conf_high DECIMAL(8,4) COMMENT '蒙特卡洛 95%%置信上界',
  mc_p_value DECIMAL(8,4) COMMENT '蒙特卡洛 p 值',
  param_robustness_return DECIMAL(8,4) COMMENT '参数稳健性年化',
  status TINYINT DEFAULT 0 COMMENT '0待运行 1运行中 2完成 3失败',
  config_json JSON,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='回测主表';

-- 回测订单
CREATE TABLE IF NOT EXISTS t_bt_order (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  bt_id BIGINT NOT NULL,
  symbol VARCHAR(20) NOT NULL,
  trade_date DATE NOT NULL,
  direction TINYINT NOT NULL COMMENT '1买 -1卖',
  price DECIMAL(12,4),
  volume INT,
  commission DECIMAL(12,4),
  stamp_tax DECIMAL(12,4),
  slippage DECIMAL(12,4),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  KEY idx_bt (bt_id)
) ENGINE=InnoDB COMMENT='回测订单';

-- 回测每日净值
CREATE TABLE IF NOT EXISTS t_bt_nav (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  bt_id BIGINT NOT NULL,
  trade_date DATE NOT NULL,
  nav DECIMAL(12,6),
  equity DECIMAL(18,2),
  cash DECIMAL(18,2),
  positions_value DECIMAL(18,2),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_bt_date (bt_id, trade_date)
) ENGINE=InnoDB COMMENT='回测每日净值';

-- 回测持仓快照
CREATE TABLE IF NOT EXISTS t_bt_position (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  bt_id BIGINT NOT NULL,
  symbol VARCHAR(20) NOT NULL,
  trade_date DATE NOT NULL,
  volume INT,
  avg_cost DECIMAL(12,4),
  market_value DECIMAL(18,2),
  pnl DECIMAL(18,2),
  UNIQUE KEY uk_bt_sym_date (bt_id, symbol, trade_date)
) ENGINE=InnoDB COMMENT='回测持仓快照';

-- ============================================================
--  样本数据：沪深 300 部分成分股（用于快速跑通）
-- ============================================================
INSERT INTO t_stock (symbol, exchange, name, industry, index_code, list_date) VALUES
('600519','SH','贵州茅台','白酒','hs300','2001-08-27'),
('601318','SH','中国平安','保险','hs300','2007-03-01'),
('000858','SZ','五粮液','白酒','hs300','1998-04-27'),
('600036','SH','招商银行','银行','hs300','2002-04-09'),
('601012','SH','隆基绿能','光伏','hs300','2012-04-11'),
('300750','SZ','宁德时代','电池','hs300','2018-06-11'),
('002594','SZ','比亚迪','新能源车','hs300','2011-06-30'),
('600276','SH','恒瑞医药','医药','hs300','2000-10-18'),
('601899','SH','紫金矿业','有色','hs300','2008-04-25'),
('600900','SH','长江电力','电力','hs300','2003-11-18');
