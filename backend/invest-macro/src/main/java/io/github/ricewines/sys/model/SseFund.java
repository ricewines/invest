package io.github.ricewines.sys.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/// 上交所基金信息
@Data
public class SseFund {

    private String listingDate;

    @JsonProperty("LAW_FIRM")
    private String lawFirm;

    @JsonProperty("CONTACT_MOBILE")
    private String contactMobile;

    private String subClass;
    private String fundManager;
    private String companyName;

    @JsonProperty("INDEX_NAME")
    private String indexName;

    private String fundAbbr;
    private String fundType;
    private String fundCode;

    @JsonProperty("INDEX_CODE")
    private String indexCode;

    private String secNameFull;

    @JsonProperty("TRUSTEE_NAME")
    private String trusteeName;

    /// 四大类分类代码（服务端归类后填充：stock/bond/money/commodity/other）
    private String category;

    /// 四大类分类中文标签（服务端归类后填充：股票/债券/货币/商品/其他）
    private String categoryLabel;

    /// 交易所标识：SSE 上交所 / SZSE 深交所（服务端合并后填充）
    private String exchange;

    /// 基金规模（深交所「当前规模/万份」，上交所为空）
    private String fundScale;
}
