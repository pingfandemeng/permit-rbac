package com.company.permit.system.app.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.company.permit.framework.web.Constants;
import com.company.permit.framework.web.ErrorCode;
import com.company.permit.framework.web.PageResult;
import com.company.permit.framework.web.ServiceException;
import com.company.permit.system.app.dto.AppCreateDTO;
import com.company.permit.system.app.dto.AppQueryDTO;
import com.company.permit.system.app.dto.AppUpdateDTO;
import com.company.permit.system.app.entity.SysApp;
import com.company.permit.system.app.mapper.SysAppMapper;
import com.company.permit.system.app.support.AppCredentials;
import com.company.permit.system.app.support.AppRateLimiter;
import com.company.permit.system.app.vo.AppSecretVO;
import com.company.permit.system.app.vo.AppStatVO;
import com.company.permit.system.app.vo.AppVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SysAppServiceImpl implements SysAppService {

    private static final int DEFAULT_QPS = 500;

    private final SysAppMapper appMapper;
    private final AppAccessService accessService;
    private final AppRateLimiter rateLimiter;

    @Override
    public PageResult<AppVO> selectAppPage(AppQueryDTO query) {
        LambdaQueryWrapper<SysApp> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(query.getAppName()), SysApp::getAppName, query.getAppName())
                .like(StringUtils.hasText(query.getAppId()), SysApp::getAppId, query.getAppId())
                .eq(StringUtils.hasText(query.getStatus()), SysApp::getStatus, query.getStatus())
                .orderByDesc(SysApp::getId);
        Page<SysApp> page = appMapper.selectPage(new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        List<AppVO> rows = new ArrayList<>();
        for (SysApp app : page.getRecords()) {
            AppVO vo = toVo(app);
            AppStatVO today = rateLimiter.today(app.getAppId());
            vo.setTodayCalls(today.getCalls());
            vo.setTodayLimited(today.getLimited());
            rows.add(vo);
        }
        return new PageResult<>(page.getTotal(), rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppSecretVO createApp(AppCreateDTO dto) {
        checkNameUnique(dto.getAppName().trim(), null);
        String secret = AppCredentials.newSecret();
        SysApp app = new SysApp();
        app.setAppId(AppCredentials.newAppId());
        app.setAppName(dto.getAppName().trim());
        app.setSecretHash(AppCredentials.hash(secret));
        app.setSecretHint(AppCredentials.hint(secret));
        app.setQpsLimit(dto.getQpsLimit() == null ? DEFAULT_QPS : dto.getQpsLimit());
        app.setOwner(dto.getOwner() == null ? "" : dto.getOwner().trim());
        app.setStatus(Constants.STATUS_NORMAL);
        app.setRemark(dto.getRemark());
        appMapper.insert(app);
        accessService.evict(app.getAppId());
        return secretVo(app, secret);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateApp(AppUpdateDTO dto) {
        SysApp db = requireApp(dto.getId());
        checkNameUnique(dto.getAppName().trim(), db.getId());
        db.setAppName(dto.getAppName().trim());
        db.setQpsLimit(dto.getQpsLimit());
        db.setOwner(dto.getOwner() == null ? "" : dto.getOwner().trim());
        db.setStatus(dto.getStatus() == null ? db.getStatus() : dto.getStatus());
        db.setRemark(dto.getRemark());
        if (dto.getVersion() != null) {
            db.setVersion(dto.getVersion());
        }
        int rows = appMapper.updateById(db);
        if (rows == 0) {
            throw new ServiceException(ErrorCode.C01002);
        }
        accessService.evict(db.getAppId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppSecretVO resetSecret(Long id) {
        SysApp db = requireApp(id);
        String secret = AppCredentials.newSecret();
        db.setSecretHash(AppCredentials.hash(secret));
        db.setSecretHint(AppCredentials.hint(secret));
        int rows = appMapper.updateById(db);
        if (rows == 0) {
            throw new ServiceException(ErrorCode.C01002);
        }
        accessService.evict(db.getAppId());
        return secretVo(db, secret);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeApp(Long id) {
        SysApp db = requireApp(id);
        appMapper.deleteById(db.getId());
        accessService.evict(db.getAppId());
    }

    @Override
    public List<AppStatVO> recentStats(Long id, int days) {
        SysApp db = requireApp(id);
        int d = Math.min(Math.max(days, 1), 7);
        return rateLimiter.recent(db.getAppId(), d);
    }

    private SysApp requireApp(Long id) {
        SysApp app = id == null ? null : appMapper.selectById(id);
        if (app == null) {
            throw new ServiceException(ErrorCode.B07002);
        }
        return app;
    }

    private void checkNameUnique(String name, Long excludeId) {
        Long count = appMapper.selectCount(new LambdaQueryWrapper<SysApp>()
                .eq(SysApp::getAppName, name)
                .ne(excludeId != null, SysApp::getId, excludeId));
        if (count != null && count > 0) {
            throw new ServiceException(ErrorCode.B07001);
        }
    }

    private AppSecretVO secretVo(SysApp app, String secret) {
        AppSecretVO vo = new AppSecretVO();
        vo.setId(app.getId());
        vo.setAppId(app.getAppId());
        vo.setAppSecret(secret);
        return vo;
    }

    private AppVO toVo(SysApp app) {
        AppVO vo = new AppVO();
        vo.setId(app.getId());
        vo.setAppId(app.getAppId());
        vo.setAppName(app.getAppName());
        vo.setSecretHint(app.getSecretHint());
        vo.setQpsLimit(app.getQpsLimit());
        vo.setOwner(app.getOwner());
        vo.setStatus(app.getStatus());
        vo.setVersion(app.getVersion());
        vo.setRemark(app.getRemark());
        vo.setCreateTime(app.getCreateTime());
        return vo;
    }
}
