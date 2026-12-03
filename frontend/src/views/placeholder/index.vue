<template>
  <el-card class="placeholder-card" shadow="never">
    <el-empty description="该模块开发中，接口待接入">
      <template #image>
        <el-icon :size="64" color="#c0c4cc"><Box /></el-icon>
      </template>
      <p class="tip-text">
        当前页面为第一批占位路由，业务功能将在后续批次接入真实后端接口，暂不展示模拟数据。
      </p>
    </el-empty>
  </el-card>
</template>

<script setup lang="ts"></script>

<style scoped lang="scss">
.placeholder-card {
  border-radius: 8px;
}
.tip-text {
  margin-top: 8px;
  font-size: 13px;
  color: #909399;
  max-width: 360px;
}
</style>
