package com.company.permit.system.app.service;

import com.company.permit.framework.web.PageResult;
import com.company.permit.system.app.dto.AppCreateDTO;
import com.company.permit.system.app.dto.AppQueryDTO;
import com.company.permit.system.app.dto.AppUpdateDTO;
import com.company.permit.system.app.vo.AppSecretVO;
import com.company.permit.system.app.vo.AppStatVO;
import com.company.permit.system.app.vo.AppVO;

import java.util.List;

public interface SysAppService {

    PageResult<AppVO> selectAppPage(AppQueryDTO query);

    AppSecretVO createApp(AppCreateDTO dto);

    void updateApp(AppUpdateDTO dto);

    AppSecretVO resetSecret(Long id);

    void removeApp(Long id);

    List<AppStatVO> recentStats(Long id, int days);
}
