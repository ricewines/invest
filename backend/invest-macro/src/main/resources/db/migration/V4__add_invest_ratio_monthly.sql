-- 月度投资比例推荐表（池老师出品）：每个用户每个月仅保存一份 AI 推荐内容，
-- 月内重复查询直接返回存储记录，保证同一用户同一月份推荐内容一致。
CREATE TABLE IF NOT EXISTS INVEST_RATIO_MONTHLY (
                                          ID BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键ID',
                                          USER_ID BIGINT NOT NULL COMMENT '用户ID（invest-auth 颁发令牌中的用户）',
                                          RATIO_MONTH VARCHAR(7) NOT NULL COMMENT '所属月份，格式 yyyy-MM（MONTH 为 H2 保留字，故用 RATIO_MONTH）',
                                          STRATEGY_JSON TEXT NOT NULL COMMENT 'AI 生成的原始策略 JSON',
                                          BOND_RATIO DECIMAL(6,4) NOT NULL COMMENT '债券比例（小数，如 0.2500）',
                                          STOCK_RATIO DECIMAL(6,4) NOT NULL COMMENT '股票比例（小数）',
                                          CURRENCY_RATIO DECIMAL(6,4) NOT NULL COMMENT '货币比例（小数）',
                                          COMMODITY_RATIO DECIMAL(6,4) NOT NULL COMMENT '商品比例（小数）',
                                          CREATED_AT TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '首次生成时间',
                                          UPDATED_AT TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '最近更新时间',
                                          CONSTRAINT UK_INVEST_RATIO_USER_MONTH UNIQUE (USER_ID, RATIO_MONTH)
);
