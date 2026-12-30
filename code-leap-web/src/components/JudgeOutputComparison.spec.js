import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import JudgeOutputComparison from './JudgeOutputComparison.vue'

describe('JudgeOutputComparison', () => {
  it('shows actual and expected output for wrong answer cases only', () => {
    const wrapper = mount(JudgeOutputComparison, {
      props: {
        cases: [
          { caseNo: 1, status: 'AC', actualOutput: null, expectedOutput: null },
          { caseNo: 2, status: 'WA', input: '2 2\n', actualOutput: '5 4\n', expectedOutput: '5 6\n' },
          { caseNo: 3, status: 'TLE', input: 'ignored', actualOutput: 'ignored', expectedOutput: 'ignored' },
          { caseNo: 4, status: 'WA', input: '', actualOutput: '', expectedOutput: '3\n' },
        ],
      },
    })

    const rows = wrapper.findAll('.comparison-case')
    expect(rows.map((row) => row.attributes('data-case-no'))).toEqual(['2', '4'])

    expect(rows[0].find('[data-input]').element.textContent).toBe('2 2\n')
    expect(rows[0].find('[data-output="actual"]').element.textContent).toBe('5 4\n')
    expect(rows[0].find('[data-output="expected"]').element.textContent).toBe('5 6\n')
    expect(rows[1].find('[data-input]').text()).toBe('（空输入）')
    expect(rows[1].find('[data-output="actual"]').text()).toBe('（无输出）')
    expect(rows[1].find('[data-output="expected"]').element.textContent).toBe('3\n')
    expect(wrapper.text()).toContain('2 个测试点')
  })

  it('shows missing output and leaves older wrong answers without comparison data compact', () => {
    const wrapper = mount(JudgeOutputComparison, {
      props: {
        cases: [
          { caseNo: 1, status: 'WA', message: '旧提交没有输出数据' },
          { caseNo: 2, status: 'WA', input: null, actualOutput: '42', expectedOutput: null },
        ],
      },
    })

    expect(wrapper.findAll('.comparison-case')).toHaveLength(1)
    expect(wrapper.text()).not.toContain('旧提交没有输出数据')
    expect(wrapper.find('[data-input]').text()).toBe('未记录')
    expect(wrapper.find('[data-output="actual"]').text()).toBe('42')
    expect(wrapper.find('[data-output="expected"]').text()).toBe('未记录')
  })

  it('renders nothing when no wrong answer has outputs', () => {
    const wrapper = mount(JudgeOutputComparison, {
      props: { cases: [{ caseNo: 1, status: 'AC' }, { caseNo: 2, status: 'CE' }] },
    })

    expect(wrapper.find('.output-comparison').exists()).toBe(false)
  })
})
