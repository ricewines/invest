// @author 池老师
package io.github.ricewines.sys.controller;

import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/// 北交所官方产品与证券列表直连客户端（池老师出品）
///
/// <p>北交所官网接口返回 JSONP（形如 null([...])），因此以 String 接收后由服务层解析。</p>
@HttpExchange(
        headers = {
                "Referer=https://www.bse.cn/nq/listedcompany.html",
                "User-Agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/159.0.0.0 Safari/537.36"
        }
)
public interface BseEtfClient {

    /**
     * 获取北交所「产品」栏目页面 HTML，用于判断是否新增 ETF 产品入口
     *
     * @return 页面 HTML 文本
     */
    @GetExchange("nq/listedcompany.html")
    String productPage();

    /**
     * 查询北交所证券列表（JSONP 格式，含分页信息）
     *
     * @param pageNo      页码，从 0 开始
     * @param typeJb      证券级别，固定 T
     * @param marketLevel 市场层级，固定 2（北交所）
     * @param code        证券代码筛选，空表示全部
     * @param sortField   排序字段，固定 xxzqdm
     * @param sortType    排序方向，固定 asc
     * @return JSONP 文本
     */
    @GetExchange("nqxxController/nqxxCnzq.do")
    String securities(
            @RequestParam("page") int pageNo,
            @RequestParam("typejb") String typeJb,
            @RequestParam("xxfcbj[]") String marketLevel,
            @RequestParam("xxzqdm") String code,
            @RequestParam("sortfield") String sortField,
            @RequestParam("sorttype") String sortType
    );
}
