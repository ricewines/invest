// @author 池老师
package io.github.ricewines.sys.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

/// 深交所 ShowReport/data 接口返回的一个报表数据块（池老师出品）
@Data
public class SzseReportBlock {

    /// 报表元数据（分页信息）
    private SzseMetadata metadata;

    /// 行数据：键为字段代码（sys_key/kzjcurl/nhzs/dqgm/glrmc），值可能含 HTML 标签
    private List<Map<String, String>> data;

    /// 深交所报表分页元数据
    @Data
    public static class SzseMetadata {

        /// 总记录数
        @JsonProperty("recordcount")
        private int recordCount;

        /// 总页数
        @JsonProperty("pagecount")
        private int pageCount;

        /// 当前页码
        @JsonProperty("pageno")
        private int pageNo;

        /// 每页条数（深交所 ETF 列表固定 10）
        @JsonProperty("pagesize")
        private int pageSize;
    }
}
