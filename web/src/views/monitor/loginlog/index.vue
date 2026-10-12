<template>
  <div class="page-card">
    <el-form :inline="true" :model="query" class="query-form">
      <el-form-item label="账号"><el-input v-model="query.username" clearable /></el-form-item>
      <el-form-item label="结果">
        <el-select v-model="query.status" clearable style="width:120px">
          <el-option label="成功" value="0" />
          <el-option label="失败" value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="时间">
        <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始" end-placeholder="结束" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button v-permission="['monitor:loginlog:export']" @click="doExport">导出</el-button>
        <el-button v-permission="['monitor:loginlog:remove']" @click="clean">按保留策略清理</el-button>
      </el-form-item>
    </el-form>
    <el-table :data="rows" border>
      <el-table-column prop="username" label="账号" />
      <el-table-column prop="loginIp" label="IP" />
      <el-table-column prop="browser" label="浏览器" />
      <el-table-column prop="os" label="系统" />
      <el-table-column prop="status" label="结果" width="80">
        <template #default="{ row }">{{ row.status === '0' ? '成功' : '失败' }}</template>
      </el-table-column>
      <el-table-column prop="msg" label="说明" />
      <el-table-column prop="loginTime" label="时间" width="170" />
    </el-table>
    <el-pagination v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" :total="total" layout="total, prev, pager, next" style="margin-top:12px;justify-content:flex-end" @change="load" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cleanLoginLog, listLoginLog } from '@/api/monitor/log'
import { downloadFile } from '@/utils/download'
const rows = ref([])
const total = ref(0)
const range = ref([])
const query = reactive({ username: '', status: '', beginTime: '', endTime: '', pageNum: 1, pageSize: 10 })
function applyRange() {
  query.beginTime = range.value && range.value[0] ? range.value[0] : ''
  query.endTime = range.value && range.value[1] ? range.value[1] : ''
}
async function load() {
  applyRange()
  const res = await listLoginLog(query)
  rows.value = res.data.rows || []
  total.value = res.data.total || 0
}
function doExport() {
  applyRange()
  downloadFile('/api/monitor/loginlog/export', { ...query }, '登录日志.xlsx')
}
async function clean() {
  await ElMessageBox.confirm('将删除超过系统参数「日志保留天数」的登录日志，确认继续？', '清理日志', { type: 'warning' })
  await cleanLoginLog()
  ElMessage.success('已按保留策略清理')
  load()
}
onMounted(load)
</script>
