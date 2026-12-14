<template>
  <el-container class="layout">
    <el-aside width="200px">
      <el-menu router :default-active="$route.path">
        <el-menu-item index="/">题库</el-menu-item>
        <el-menu-item index="/diagnosis">错因诊断</el-menu-item>
        <el-menu-item index="/analytics">学情分析</el-menu-item>
        <el-menu-item index="/recommendation">推荐</el-menu-item>
      </el-menu>
    </el-aside>
    <el-main>
      <router-view />
    </el-main>
  </el-container>
</template>

<style scoped>
.layout {
  min-height: 100vh;
}
</style>
