<template>
  <div class="page-card">
    <el-form :inline="true" :model="query" class="query-form" @submit.prevent="load">
      <el-form-item label="用户名">
        <el-input v-model="query.username" clearable />
      </el-form-item>
      <el-form-item label="手机号">
        <el-input v-model="query.phone" clearable />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" clearable placeholder="全部" style="width: 120px">
          <el-option label="正常" value="0" />
          <el-option label="停用" value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="部门">
        <el-tree-select
          v-model="query.deptId"
          :data="depts"
          node-key="deptId"
          check-strictly
          clearable
          placeholder="含下级"
          style="width: 200px"
          :props="{ label: 'deptName', children: 'children' }"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </el-form-item>
    </el-form>
    <div class="toolbar">
      <el-button v-permission="['system:user:add']" type="primary" @click="open(null)">新增用户</el-button>
      <el-button v-permission="['system:user:edit']" :disabled="!selection.length" @click="batchStatus('0')">批量启用</el-button>
      <el-button v-permission="['system:user:edit']" :disabled="!selection.length" @click="batchStatus('1')">批量停用</el-button>
      <el-button v-permission="['system:user:edit']" :disabled="!selection.length" @click="openRoles">批量分配角色</el-button>
      <el-button v-permission="['system:user:remove']" type="danger" :disabled="!selection.length" @click="batchRemove">批量删除</el-button>
      <el-button v-permission="['system:user:export']" @click="doExport">导出</el-button>
      <el-button v-permission="['system:user:import']" @click="importVisible = true">导入</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border @selection-change="onSelect">
      <el-table-column type="selection" width="48" :selectable="canSelect" />
      <el-table-column prop="username" label="用户名" min-width="110" />
      <el-table-column prop="nickname" label="姓名" min-width="110" />
      <el-table-column prop="deptName" label="部门" min-width="120" />
      <el-table-column prop="phone" label="手机号" min-width="120" />
      <el-table-column prop="status" label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === '0' ? 'success' : 'info'">{{ row.status === '0' ? '正常' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" min-width="160" />
      <el-table-column label="操作" width="240" fixed="right">
        <template #default="{ row }">
          <el-button v-permission="['system:user:edit']" link type="primary" @click="open(row.userId)">编辑</el-button>
          <el-button v-permission="['system:user:edit']" link type="primary" @click="toggle(row)">{{ row.status === '0' ? '停用' : '启用' }}</el-button>
          <el-button v-permission="['system:user:resetPwd']" link type="primary" @click="resetPwd(row)">重置密码</el-button>
          <el-button v-permission="['system:user:remove']" link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination
      v-model:current-page="query.pageNum"
      v-model:page-size="query.pageSize"
      :total="total"
      layout="total, sizes, prev, pager, next"
      style="margin-top: 12px; justify-content: flex-end"
      @change="load"
    />
    <UserDialog v-model="dialogVisible" :user-id="currentId" @success="load" />

    <el-dialog v-model="roleVisible" title="批量分配角色" width="420px">
      <p class="hint">追加所选角色，不清空用户已有角色。超级管理员与当前登录账号会被跳过。</p>
      <el-select v-model="roleIds" multiple placeholder="选择角色" style="width: 100%">
        <el-option v-for="item in roles" :key="item.roleId" :label="item.roleName" :value="item.roleId" />
      </el-select>
      <template #footer>
        <el-button @click="roleVisible = false">取消</el-button>
        <el-button type="primary" @click="submitRoles">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importVisible" title="导入用户" width="520px" @closed="resetImport">
      <p class="hint">请使用模板。列：用户名、姓名、手机号、邮箱、部门编码、角色编码。多个角色用英文逗号分隔。校验全部通过后才会写入，初始密码取系统参数，首次登录需修改。</p>
      <div class="toolbar">
        <el-button @click="downloadTemplate">下载模板</el-button>
        <el-upload :auto-upload="false" :limit="1" accept=".xlsx,.xls" :on-change="onFile" :on-remove="() => (rawFile = null)">
          <el-button type="primary">选择文件</el-button>
        </el-upload>
      </div>
      <el-alert v-if="importErrors.length" type="error" :closable="false" style="margin-top: 12px" title="校验未通过，未写入任何数据">
        <div v-for="(item, index) in importErrors" :key="index">{{ item }}</div>
      </el-alert>
      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
        <el-button type="primary" :loading="importing" @click="submitImport">开始导入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  batchDeleteUsers,
  batchUserRoles,
  batchUserStatus,
  changeUserStatus,
  deleteUser,
  importUsers,
  listUser,
  resetUserPwd
} from '@/api/system/user'
import { deptTree } from '@/api/system/dept'
import { roleOptions } from '@/api/system/role'
import { downloadFile } from '@/utils/download'
import { useUserStore } from '@/stores/useUserStore'
import UserDialog from './UserDialog.vue'

const userStore = useUserStore()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const depts = ref([])
const roles = ref([])
const selection = ref([])
const dialogVisible = ref(false)
const currentId = ref(null)
const roleVisible = ref(false)
const roleIds = ref([])
const importVisible = ref(false)
const importing = ref(false)
const rawFile = ref(null)
const importErrors = ref([])
const query = reactive({ username: '', phone: '', status: '', deptId: null, pageNum: 1, pageSize: 10 })

function canSelect(row) {
  return row.userId !== 1 && row.userId !== userStore.userId
}
function onSelect(list) {
  selection.value = list
}
async function load() {
  loading.value = true
  try {
    const res = await listUser(query)
    rows.value = res.data.rows || []
    total.value = res.data.total || 0
  } finally {
    loading.value = false
  }
}
function reset() {
  query.username = ''
  query.phone = ''
  query.status = ''
  query.deptId = null
  query.pageNum = 1
  load()
}
function open(id) {
  currentId.value = id
  dialogVisible.value = true
}
async function toggle(row) {
  await changeUserStatus(row.userId, row.status === '0' ? '1' : '0')
  ElMessage.success('已更新状态')
  load()
}
async function resetPwd(row) {
  await ElMessageBox.confirm(`将 ${row.username} 的密码重置为系统默认密码？`, '重置密码', { type: 'warning' })
  await resetUserPwd(row.userId)
  ElMessage.success('已重置，用户下次登录需修改密码')
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除用户 ${row.username}？`, '提示', { type: 'warning' })
  await deleteUser(row.userId)
  ElMessage.success('已删除')
  load()
}
function selectedIds() {
  return selection.value.map((item) => item.userId)
}
async function batchStatus(status) {
  const action = status === '0' ? '启用' : '停用'
  await ElMessageBox.confirm(`确认${action}选中的 ${selection.value.length} 个用户？受保护账号会被跳过。`, '批量' + action, { type: 'warning' })
  const res = await batchUserStatus(selectedIds(), status)
  ElMessage.success(`已${action} ${res.data} 条`)
  load()
}
function openRoles() {
  roleIds.value = []
  roleVisible.value = true
}
async function submitRoles() {
  if (!roleIds.value.length) {
    ElMessage.warning('请选择角色')
    return
  }
  const res = await batchUserRoles(selectedIds(), roleIds.value)
  ElMessage.success(`已为 ${res.data} 个用户追加角色`)
  roleVisible.value = false
  load()
}
async function batchRemove() {
  await ElMessageBox.confirm(`确认删除选中的 ${selection.value.length} 个用户？超级管理员与当前账号会被跳过。`, '批量删除', { type: 'warning' })
  const res = await batchDeleteUsers(selectedIds())
  ElMessage.success(`已删除 ${res.data} 条`)
  load()
}
function doExport() {
  downloadFile('/api/system/user/export', { ...query }, '用户数据.xlsx')
}
function downloadTemplate() {
  downloadFile('/api/system/user/importTemplate', {}, '用户导入模板.xlsx')
}
function onFile(file) {
  rawFile.value = file.raw
  importErrors.value = []
}
function resetImport() {
  rawFile.value = null
  importErrors.value = []
}
async function submitImport() {
  if (!rawFile.value) {
    ElMessage.warning('请选择 Excel 文件')
    return
  }
  importing.value = true
  importErrors.value = []
  try {
    const res = await importUsers(rawFile.value)
    ElMessage.success(`已导入 ${res.data.successCount} 条`)
    importVisible.value = false
    load()
  } catch (e) {
    importErrors.value = (e && e.data && e.data.errors) || []
  } finally {
    importing.value = false
  }
}
onMounted(async () => {
  const [deptRes, roleRes] = await Promise.all([deptTree(), roleOptions()])
  depts.value = deptRes.data || []
  roles.value = roleRes.data || []
  load()
})
</script>

<style scoped>
.hint { color: #6b7c86; font-size: 13px; line-height: 1.6; margin-bottom: 12px; }
</style>
