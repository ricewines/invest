// @author 池老师
package io.github.ricewines.sys.controller;

import io.github.ricewines.sys.model.SzseReportBlock;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.List;

/// 深交所 ETF 列表直连 API（池老师出品）
///
/// <p>对应官方页面 https://www.szse.cn/market/product/list/etfList/index.html 的后台 JSON 接口，
/// CATALOGID=1945、TABKEY=tab1，服务端每页固定 10 条，按 PAGENO 翻页。</p>
@HttpExchange(
        url = "api/report/ShowReport/data",
        headers = {
                "Referer=https://www.szse.cn/market/product/list/etfList/index.html",
                "User-Agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/159.0.0.0 Safari/537.36"
        }
)
public interface SzseFundController {

    /**
     * 查询深交所 ETF 列表单页数据（直连 JSON API）
     *
     * @param showType  固定 JSON
     * @param catalogId 固定 1945（ETF 列表）
     * @param tabKey    固定 tab1
     * @param pageNo    页码，从 1 开始
     * @return 报表数据块列表（含 metadata 分页信息与 data 行数据）
     */
    @GetExchange
    List<SzseReportBlock> etfReport(
            @RequestParam("SHOWTYPE") String showType,
            @RequestParam("CATALOGID") String catalogId,
            @RequestParam("TABKEY") String tabKey,
            @RequestParam("PAGENO") int pageNo
    );
}
