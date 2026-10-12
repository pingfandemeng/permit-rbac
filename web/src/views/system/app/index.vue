<template>
  <div class="page-card">
    <el-form :inline="true" :model="query" class="query-form">
      <el-form-item label="接入方名称"><el-input v-model="query.appName" clearable /></el-form-item>
      <el-form-item label="appId"><el-input v-model="query.appId" clearable /></el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" clearable placeholder="全部" style="width:110px">
          <el-option label="正常" value="0" />
          <el-option label="停用" value="1" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button v-permission="['system:app:add']" type="primary" @click="openCreate">新增接入方</el-button>
      </el-form-item>
    </el-form>

    <el-alert
      class="tip"
      type="info"
      :closable="false"
      show-icon
      title="业务系统调用 GET /api/auth/check 时需携带请求头 X-App-Id、X-App-Secret；限流按 appId 统计，超限返回 HTTP 429。"
    />

    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="appName" label="接入方名称" min-width="160" />
      <el-table-column prop="appId" label="appId" min-width="190" />
      <el-table-column prop="secretHint" label="appSecret" width="120" />
      <el-table-column prop="qpsLimit" label="QPS 上限" width="100" />
      <el-table-column prop="owner" label="负责人" min-width="120" />
      <el-table-column label="今日放行 / 限流" width="140">
        <template #default="{ row }">
          <el-link type="primary" @click="openStats(row)">{{ row.todayCalls }} / {{ row.todayLimited }}</el-link>
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.status === '0' ? 'success' : 'info'">{{ row.status === '0' ? '正常' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="260" fixed="right">
        <template #default="{ row }">
          <el-button v-permission="['system:app:edit']" link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button v-permission="['system:app:resetSecret']" link type="warning" @click="resetSecret(row)">重置密钥</el-button>
          <el-button v-permission="['system:app:remove']" link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination
      v-model:current-page="query.pageNum"
      v-model:page-size="query.pageSize"
      :total="total"
      layout="total, prev, pager, next"
      style="margin-top:12px;justify-content:flex-end"
      @change="load"
    />

    <el-dialog v-model="formVisible" :title="form.id ? '编辑接入方' : '新增接入方'" width="480px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="接入方名称"><el-input v-model="form.appName" maxlength="100" /></el-form-item>
        <el-form-item label="QPS 上限">
          <el-input-number v-model="form.qpsLimit" :min="1" :max="100000" />
        </el-form-item>
        <el-form-item label="负责人"><el-input v-model="form.owner" maxlength="100" /></el-form-item>
        <el-form-item v-if="form.id" label="状态">
          <el-radio-group v-model="form.status">
            <el-radio label="0">正常</el-radio>
            <el-radio label="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" maxlength="500" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="secretVisible" title="接入凭证" width="520px" :close-on-click-modal="false">
      <el-alert type="warning" :closable="false" show-icon title="appSecret 仅展示这一次，关闭后无法再次查看，请立即保存。" />
      <el-form label-width="90px" style="margin-top:16px">
        <el-form-item label="appId">
          <el-input :model-value="secret.appId" readonly>
            <template #append><el-button @click="copy(secret.appId)">复制</el-button></template>
          </el-input>
        </el-form-item>
        <el-form-item label="appSecret">
          <el-input :model-value="secret.appSecret" readonly>
            <template #append><el-button @click="copy(secret.appSecret)">复制</el-button></template>
          </el-input>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="secretVisible = false">我已保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="statsVisible" :title="`调用统计 - ${statsApp}`" width="460px">
      <el-table :data="stats" border size="small">
        <el-table-column prop="date" label="日期" />
        <el-table-column prop="calls" label="放行次数" />
        <el-table-column prop="limited" label="被限流次数" />
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { addApp, appStats, deleteApp, listApp, resetAppSecret, updateApp } from '@/api/system/app'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ appName: '', appId: '', status: '', pageNum: 1, pageSize: 10 })

const formVisible = ref(false)
const form = reactive({ id: null, appName: '', qpsLimit: 500, owner: '', status: '0', remark: '', version: 0 })

const secretVisible = ref(false)
const secret = reactive({ appId: '', appSecret: '' })

const statsVisible = ref(false)
const statsApp = ref('')
const stats = ref([])

async function load() {
  loading.value = true
  try {
    const res = await listApp(query)
    rows.value = res.data.rows || []
    total.value = res.data.total || 0
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, { id: null, appName: '', qpsLimit: 500, owner: '', status: '0', remark: '', version: 0 })
  formVisible.value = true
}

function openEdit(row) {
  Object.assign(form, row)
  formVisible.value = true
}

function showSecret(data) {
  secret.appId = data.appId
  secret.appSecret = data.appSecret
  secretVisible.value = true
}

async function save() {
  if (!form.appName || !form.appName.trim()) {
    ElMessage.warning('请填写接入方名称')
    return
  }
  if (form.id) {
    await updateApp(form)
    ElMessage.success('保存成功')
  } else {
    const res = await addApp(form)
    showSecret(res.data)
  }
  formVisible.value = false
  load()
}

async function resetSecret(row) {
  await ElMessageBox.confirm(`重置后旧密钥立即失效，接入方「${row.appName}」需更新配置，确认重置？`, '提示', { type: 'warning' })
  const res = await resetAppSecret(row.id)
  showSecret(res.data)
  load()
}

async function remove(row) {
  await ElMessageBox.confirm(`确认删除接入方「${row.appName}」？删除后其调用将被拒绝。`, '提示', { type: 'warning' })
  await deleteApp(row.id)
  ElMessage.success('已删除')
  load()
}

async function openStats(row) {
  statsApp.value = row.appName
  const res = await appStats(row.id, 7)
  stats.value = res.data || []
  statsVisible.value = true
}

async function copy(text) {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制')
  } catch (e) {
    ElMessage.warning('当前环境不支持一键复制，请手动选中复制')
  }
}

onMounted(load)
</script>

<style scoped>
.tip {
  margin-bottom: 12px;
}
</style>
