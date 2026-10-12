<template>
  <div class="page-card" v-loading="loading">
    <h2>服务监控</h2>
    <el-descriptions :column="2" border>
      <el-descriptions-item label="应用">{{ info.appName }}</el-descriptions-item>
      <el-descriptions-item label="版本">{{ info.version }}</el-descriptions-item>
      <el-descriptions-item label="启动时间">{{ info.startTime }}</el-descriptions-item>
      <el-descriptions-item label="运行时长">{{ info.uptime }}</el-descriptions-item>
      <el-descriptions-item label="MySQL">
        <el-tag :type="info.mysqlStatus === 'UP' ? 'success' : 'danger'">{{ info.mysqlStatus || '-' }}</el-tag>
        <span class="msg">{{ info.mysqlMessage }}</span>
      </el-descriptions-item>
      <el-descriptions-item label="Redis">
        <el-tag :type="info.redisStatus === 'UP' ? 'success' : 'danger'">{{ info.redisStatus || '-' }}</el-tag>
        <span class="msg">{{ info.redisMessage }}</span>
      </el-descriptions-item>
    </el-descriptions>
    <el-button style="margin-top: 16px" @click="load">刷新</el-button>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { getServerInfo } from '@/api/monitor/log'

const loading = ref(false)
const info = ref({})

async function load() {
  loading.value = true
  try {
    const res = await getServerInfo()
    info.value = res.data || {}
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.msg { margin-left: 8px; color: #6b7c86; }
</style>
