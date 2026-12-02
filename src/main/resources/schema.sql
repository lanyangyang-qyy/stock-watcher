-- 观察池（用户手动添加的监控标的）
CREATE TABLE IF NOT EXISTS watch_pool (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    code       VARCHAR(20) NOT NULL COMMENT '腾讯格式代码，如 sz000859',
    name       VARCHAR(40) DEFAULT NULL COMMENT '名称',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '行情观察池';

-- 行情快照历史（预留：评分/选股结果归档）
CREATE TABLE IF NOT EXISTS quote_history (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    code       VARCHAR(20) NOT NULL,
    name       VARCHAR(40),
    price      DECIMAL(12, 4),
    change_pct DECIMAL(8, 4),
    score      DECIMAL(6, 2),
    snap_date  DATE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    KEY idx_code_date (code, snap_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '行情快照历史';

-- 自学习评分样本（替代原 history.csv）
CREATE TABLE IF NOT EXISTS learn_sample (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    snap_date    DATE NOT NULL COMMENT '评分日期',
    code         VARCHAR(20) NOT NULL,
    name         VARCHAR(40),
    fund_score   DECIMAL(6, 2) COMMENT '资金面因子分',
    trend_score  DECIMAL(6, 2) COMMENT '走势面因子分',
    volume_score DECIMAL(6, 2) COMMENT '量能面因子分',
    market_score DECIMAL(6, 2) COMMENT '大盘面因子分',
    total_score  DECIMAL(6, 2) COMMENT '总分',
    actual_change DECIMAL(8, 4) DEFAULT NULL COMMENT '次日实际涨跌幅%',
    hit          TINYINT(1) DEFAULT NULL COMMENT '预测是否命中',
    created_at   TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_date_code (snap_date, code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '自学习评分样本';
