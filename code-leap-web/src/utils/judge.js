const JUDGE_STATUSES = {
  PENDING: { label: '排队中', type: 'info' },
  JUDGING: { label: '判题中', type: 'warning' },
  AC: { label: '答案正确', type: 'success' },
  WA: { label: '答案错误', type: 'danger' },
  TLE: { label: '运行超时', type: 'danger' },
  MLE: { label: '内存超限', type: 'danger' },
  OLE: { label: '输出超限', type: 'danger' },
  RE: { label: '运行错误', type: 'danger' },
  CE: { label: '编译错误', type: 'danger' },
  SE: { label: '系统错误', type: 'danger' },
}

export const judgeStatusOf = (status) => JUDGE_STATUSES[status] ?? { label: status, type: 'info' }

export const isJudgeRunning = (status) => status === 'PENDING' || status === 'JUDGING'

export const submissionDetailRoute = (problemId, submissionId) => ({
  name: 'problem-detail',
  params: { id: problemId },
  query: { tab: 'history', submissionId: String(submissionId) },
})

export const formatJudgeTime = (value) => {
  if (!value) return '-'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false })
}
