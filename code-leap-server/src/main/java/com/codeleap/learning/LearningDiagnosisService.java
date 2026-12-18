package com.codeleap.learning;

import java.util.List;

import com.codeleap.judge.JudgeCaseResult;
import com.codeleap.judge.JudgeStatus;

import org.springframework.stereotype.Service;

/** 根据确定的判题证据生成可解释诊断，不依赖外部模型，也不读取隐藏输入。 */
@Service
public class LearningDiagnosisService {

    public String categoryFor(String status) {
        if (JudgeStatus.AC.name().equals(status)) return "SOLVED";
        if (JudgeStatus.CE.name().equals(status)) return "COMPILE_ERROR";
        if (JudgeStatus.WA.name().equals(status)) return "WRONG_ANSWER";
        if (JudgeStatus.TLE.name().equals(status)) return "TIME_LIMIT";
        if (JudgeStatus.MLE.name().equals(status)) return "MEMORY_LIMIT";
        if (JudgeStatus.OLE.name().equals(status)) return "OUTPUT_LIMIT";
        if (JudgeStatus.RE.name().equals(status)) return "RUNTIME_ERROR";
        if (JudgeStatus.SE.name().equals(status)) return "SYSTEM_ERROR";
        return "UNKNOWN";
    }

    public LearningModels.DiagnosisVO stored(String status, String category, Integer failedCaseNo) {
        String expected = categoryFor(status);
        if (category == null || !expected.equals(category) || failedCaseNo == null
            || JudgeStatus.AC.name().equals(status) || JudgeStatus.CE.name().equals(status)) {
            return diagnose(status, List.of());
        }
        JudgeCaseResult failedCase = new JudgeCaseResult();
        failedCase.setCaseNo(failedCaseNo);
        failedCase.setStatus(JudgeStatus.WA.name());
        return diagnose(status, List.of(failedCase));
    }

    public LearningModels.DiagnosisVO diagnose(String status, List<JudgeCaseResult> cases) {
        if (JudgeStatus.AC.name().equals(status)) {
            String detail = cases == null || cases.isEmpty() ? ""
                : "本次执行了 " + cases.size() + " 个测试点。";
            return diagnosis("SOLVED", "已通过", detail + "结果正确，下一步请尝试独立复盘复杂度或完成同知识点巩固题。",
                "完成同知识点的下一道巩固题，并在复习时独立重做本题。", "MOVE_NEXT", null, "HIGH");
        }
        JudgeCaseResult failed = firstFailure(cases);
        if (JudgeStatus.CE.name().equals(status)) {
            return diagnosis("COMPILE_ERROR", "编译未通过", "代码没有通过编译器或语法检查。",
                "先处理第一条编译错误，再检查入口函数、语言版本和类型是否匹配。", "FIX_COMPILE", null, "HIGH");
        }
        if (JudgeStatus.WA.name().equals(status)) {
            Integer caseNo = failed == null ? null : failed.getCaseNo();
            String location = caseNo == null ? "已执行的测试点" : "第 " + caseNo + " 个测试点";
            return diagnosis("WRONG_ANSWER", "答案不一致", location + "输出与期望结果不一致。",
                "先用样例和最小心边界手算结果，再检查循环范围、条件判断以及换行和多余输出。",
                "CHECK_LOGIC", caseNo, "HIGH");
        }
        if (JudgeStatus.TLE.name().equals(status)) {
            return diagnosis("TIME_LIMIT", "运行超时", "程序在限制时间内没有完成测试。",
                "估算循环次数和每个操作的成本；优先检查重复扫描、深层递归，以及是否能在一次遍历中维护答案。",
                "IMPROVE_COMPLEXITY", failed == null ? null : failed.getCaseNo(), "HIGH");
        }
        if (JudgeStatus.MLE.name().equals(status)) {
            return diagnosis("MEMORY_LIMIT", "内存超限", "程序占用的内存超过题目限制。",
                "检查是否保存了不必要的历史状态、复制了大数组，或递归栈过深；尝试改为滚动状态或原地处理。",
                "REDUCE_MEMORY", failed == null ? null : failed.getCaseNo(), "HIGH");
        }
        if (JudgeStatus.OLE.name().equals(status)) {
            return diagnosis("OUTPUT_LIMIT", "输出超限", "程序输出了远多于答案的内容。",
                "检查是否存在无法退出的输出循环、调试代码或错误的结束条件，只输出题目要求的答案。",
                "FIX_OUTPUT", failed == null ? null : failed.getCaseNo(), "HIGH");
        }
        if (JudgeStatus.RE.name().equals(status)) {
            return diagnosis("RUNTIME_ERROR", "运行时错误", "程序在测试点执行期间异常退出。",
                "重点检查空输入、数组越界、除零、空指针和递归终止条件，并用最小输入重新运行。",
                "FIX_BOUNDARY", failed == null ? null : failed.getCaseNo(), "HIGH");
        }
        if (JudgeStatus.SE.name().equals(status)) {
            return diagnosis("SYSTEM_ERROR", "判题服务异常", "本次结果来自平台或判题服务，不能据此判断代码错误。",
                "请稍后重新提交；如果多次出现，请把提交编号反馈给管理员。", "RETRY_LATER", null, "MEDIUM");
        }
        return diagnosis("UNKNOWN", "等待诊断", "当前结果还不足以生成可靠归因。",
            "等待判题完成后刷新本页。", "WAIT", null, "LOW");
    }

    private static JudgeCaseResult firstFailure(List<JudgeCaseResult> cases) {
        if (cases == null) {
            return null;
        }
        return cases.stream().filter(item -> !JudgeStatus.AC.name().equals(item.getStatus()))
            .findFirst().orElse(null);
    }

    private static LearningModels.DiagnosisVO diagnosis(String category, String title, String summary,
                                                        String suggestion, String nextAction,
                                                        Integer failedCaseNo, String confidence) {
        return new LearningModels.DiagnosisVO(category, title, summary, suggestion, nextAction,
            failedCaseNo, confidence);
    }
}
