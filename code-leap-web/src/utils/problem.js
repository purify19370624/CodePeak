export const DIFFICULTIES = [
  { value: 1, label: '简单', type: 'success' },
  { value: 2, label: '中等', type: 'warning' },
  { value: 3, label: '困难', type: 'danger' },
]

export const PROBLEM_TYPES = [
  { value: 'PROGRAMMING', label: '编程题' },
  { value: 'CHOICE', label: '选择题' },
  { value: 'FILL', label: '填空题' },
]

export const COMPLEXITIES = [
  'O(1)',
  'O(log n)',
  'O(n)',
  'O(n log n)',
  'O(n + m)',
  'O(n * m)',
  'O(n²)',
  'O(n³)',
  'O(2ⁿ)',
  'O(n!)',
]

export const JUDGE_LANGUAGES = [
  { value: 'cpp', label: 'C++' },
  { value: 'java', label: 'Java' },
  { value: 'python', label: 'Python' },
  { value: 'rust', label: 'Rust' },
  { value: 'javascript', label: 'JavaScript' },
]

export const languageLabel = (value) =>
  JUDGE_LANGUAGES.find((item) => item.value === value)?.label ?? value

export const difficultyOf = (value) =>
  DIFFICULTIES.find((item) => item.value === value) ?? { label: '未知', type: 'info' }

export const typeLabel = (value) => PROBLEM_TYPES.find((item) => item.value === value)?.label ?? value
