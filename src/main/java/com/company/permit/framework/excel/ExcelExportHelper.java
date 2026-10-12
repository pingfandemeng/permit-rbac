package com.company.permit.framework.excel;

import com.alibaba.excel.EasyExcel;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.List;

public final class ExcelExportHelper {
    private ExcelExportHelper() {
    }

    public static <T> void write(HttpServletResponse response, String filename, String sheet,
                                 Class<T> head, List<T> rows) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("UTF-8");
        String encoded = URLEncoder.encode(filename, "UTF-8").replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=UTF-8''" + encoded + ".xlsx");
        EasyExcel.write(response.getOutputStream(), head).sheet(sheet).doWrite(rows);
    }
}
