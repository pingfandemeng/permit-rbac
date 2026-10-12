<template>
  <div class="page-card" v-loading="loading">
    <h2>个人中心</h2>
    <el-descriptions :column="2" border>
      <el-descriptions-item label="用户名">{{ profile.username }}</el-descriptions-item>
      <el-descriptions-item label="姓名">{{ profile.nickname }}</el-descriptions-item>
      <el-descriptions-item label="部门">{{ profile.deptName }}</el-descriptions-item>
      <el-descriptions-item label="手机号">{{ profile.phone }}</el-descriptions-item>
      <el-descriptions-item label="邮箱">{{ profile.email }}</el-descriptions-item>
      <el-descriptions-item label="角色">{{ (profile.roles || []).join('、') }}</el-descriptions-item>
    </el-descriptions>
    <h3 style="margin-top:24px">权限标识</h3>
    <el-tag v-for="p in profile.permissions || []" :key="p" style="margin: 0 8px 8px 0">{{ p }}</el-tag>
    <h3 style="margin-top:24px">修改资料</h3>
    <el-form :model="form" label-width="80px" style="max-width:480px">
      <el-form-item label="姓名"><el-input v-model="form.nickname" /></el-form-item>
      <el-form-item label="手机号"><el-input v-model="form.phone" /></el-form-item>
      <el-form-item label="邮箱"><el-input v-model="form.email" /></el-form-item>
      <el-form-item><el-button type="primary" @click="save">保存</el-button></el-form-item>
    </el-form>
    <h3 style="margin-top:24px">修改密码</h3>
    <p class="hint">至少 8 位，并满足系统参数中的字母、数字、特殊字符要求。保存后当前会话失效，需用新密码重新登录。</p>
    <el-form ref="pwdRef" :model="pwd" :rules="pwdRules" label-width="100px" style="max-width:480px">
      <el-form-item label="旧密码" prop="oldPassword">
        <el-input v-model="pwd.oldPassword" type="password" show-password />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input v-model="pwd.newPassword" type="password" show-password />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirmPassword">
        <el-input v-model="pwd.confirmPassword" type="password" show-password />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="pwdLoading" @click="changePwd">保存并重新登录</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCaptcha } from '@/api/auth'
import { getProfile, updatePassword, updateProfile } from '@/api/system/profile'
import { encryptPassword } from '@/utils/crypto'
import { useUserStore } from '@/stores/useUserStore'
import { usePermissionStore } from '@/stores/usePermissionStore'
import { resetRouter } from '@/router'

const router = useRouter()
const userStore = useUserStore()
const permissionStore = usePermissionStore()
const loading = ref(false)
const pwdLoading = ref(false)
const publicKey = ref('')
const profile = ref({})
const form = reactive({ nickname: '', phone: '', email: '' })
const pwdRef = ref()
const pwd = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const pwdRules = {
  oldPassword: [{ required: true, message: '请输入旧密码', trigger: 'blur' }],
  newPassword: [{ required: true, message: '请输入新密码', trigger: 'blur' }],
  confirmPassword: [{ required: true, message: '请确认新密码', trigger: 'blur' }]
}
async function load() {
  loading.value = true
  try {
    const res = await getProfile()
    profile.value = res.data
    Object.assign(form, { nickname: res.data.nickname, phone: res.data.phone, email: res.data.email })
  } finally { loading.value = false }
}
async function save() {
  await updateProfile(form)
  ElMessage.success('已保存')
  load()
}
async function changePwd() {
  await pwdRef.value.validate()
  pwdLoading.value = true
  try {
    await updatePassword({
      oldPassword: encryptPassword(pwd.oldPassword, publicKey.value),
      newPassword: encryptPassword(pwd.newPassword, publicKey.value),
      confirmPassword: encryptPassword(pwd.confirmPassword, publicKey.value)
    })
    ElMessage.success('密码已更新，请重新登录')
    await userStore.logout()
    permissionStore.reset()
    resetRouter()
    router.replace('/login')
  } finally {
    pwdLoading.value = false
  }
}
onMounted(async () => {
  const captcha = await getCaptcha()
  publicKey.value = captcha.data.publicKey
  load()
})
</script>

<style scoped>
.hint { color: #6b7c86; font-size: 13px; }
</style>
