package com.company.permit.system.user.excel;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class UserImportResultVO {
    private int successCount;
    private List<String> errors = new ArrayList<>();
}
