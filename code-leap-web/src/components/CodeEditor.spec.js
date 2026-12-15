import { flushPromises, mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import { describe, expect, it } from 'vitest'
import CodeEditor from './CodeEditor.vue'

describe('CodeEditor', () => {
  it('renders code and follows external model and language changes', async () => {
    const wrapper = mount(CodeEditor, {
      props: { modelValue: 'int main() { return 0; }', language: 'cpp' },
      attachTo: document.body,
    })
    await flushPromises()
    expect(wrapper.find('.cm-editor').exists()).toBe(true)
    expect(wrapper.find('.cm-content').text()).toContain('int main()')

    await wrapper.setProps({ modelValue: 'print(42)', language: 'python' })
    await nextTick()
    await flushPromises()
    expect(wrapper.find('.cm-content').text()).toContain('print(42)')
    wrapper.unmount()
  })
})
