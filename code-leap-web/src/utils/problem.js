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

int main() {
    ios::sync_with_stdio(false);
    cin.tie(nullptr);

    // 请在此编写代码
    return 0;
}`,
  java: `import java.io.*;
import java.util.*;

public class Main {
    public static void main(String[] args) throws Exception {
        Scanner in = new Scanner(System.in);
        StringBuilder out = new StringBuilder();

        // 请在此编写代码

        System.out.print(out);
    }
}`,
  python: `import sys


def solve():
    data = sys.stdin.read().split()
    # 请在此编写代码


if __name__ == "__main__":
    solve()
`,
  rust: `use std::io::{self, Read};

fn main() {
    let mut input = String::new();
    io::stdin().read_to_string(&mut input).expect("read input");

    // 请在此编写代码
}
`,
  javascript: `const fs = require('fs');
const input = fs.readFileSync(0, 'utf8').trim().split(/\\s+/);

// 请在此编写代码
`,
}

export const languageLabel = (value) =>
  JUDGE_LANGUAGES.find((item) => item.value === value)?.label ?? value

export const difficultyOf = (value) =>
  DIFFICULTIES.find((item) => item.value === value) ?? { label: '未知', type: 'info' }

export const typeLabel = (value) => PROBLEM_TYPES.find((item) => item.value === value)?.label ?? value
