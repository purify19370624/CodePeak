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

export const DEFAULT_CODE_TEMPLATES = {
  cpp: `#include <bits/stdc++.h>
using namespace std;

class Solution {
public:
    long long solve(long long n) {
        // TODO
        return {};
    }
};`,
  java: `import java.util.*;

class Solution {
    public long solve(long n) {
        // TODO
        return 0L;
    }
}`,
  python: `from typing import List

class Solution:
    def solve(self, n: int) -> int:
        # TODO
        pass`,
  rust: `struct Solution;

impl Solution {
    pub fn solve(n: i64) -> i64 {
        // TODO
        todo!()
    }
}`,
  javascript: `/**
 * @param {number} n
 * @return {number}
 */
var solve = function(n) {
    // TODO
};`,
}

const HARNESS_MARKERS = {
  cpp: '/* __CODELEAP_HARNESS_START__ */',
  java: '/* __CODELEAP_HARNESS_START__ */',
  python: '# __CODELEAP_HARNESS_START__',
  rust: '// __CODELEAP_HARNESS_START__',
  javascript: '/* __CODELEAP_HARNESS_START__ */',
}

export function stripGeneratedHarness(code, language) {
  if (typeof code !== 'string') return ''
  const marker = HARNESS_MARKERS[language]
  if (!marker) return code
  const index = code.indexOf(marker)
  return index >= 0 ? code.slice(0, index).trimEnd() : code
}

export const languageLabel = (value) =>
  JUDGE_LANGUAGES.find((item) => item.value === value)?.label ?? value

export const difficultyOf = (value) =>
  DIFFICULTIES.find((item) => item.value === value) ?? { label: '未知', type: 'info' }

export const typeLabel = (value) => PROBLEM_TYPES.find((item) => item.value === value)?.label ?? value
