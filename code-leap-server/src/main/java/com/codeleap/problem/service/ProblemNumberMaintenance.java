package com.codeleap.problem.service;

import com.codeleap.problem.mapper.ProblemMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 启动时修复历史版本遗留的草稿占号、删除占号和已发布题号空洞。 */
@Component
public class ProblemNumberMaintenance {

    private static final Logger log = LoggerFactory.getLogger(ProblemNumberMaintenance.class);

    private final ProblemMapper problemMapper;
    private final ProblemNumberCompactionService compactionService;

    public ProblemNumberMaintenance(ProblemMapper problemMapper,
                                    ProblemNumberCompactionService compactionService) {
        this.problemMapper = problemMapper;
        this.compactionService = compactionService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void repairLegacyNumbers() {
        if (problemMapper.countLegacyProblemNumbers() == 0) {
            return;
        }
        int repaired = compactionService.compact();
        if (repaired > 0) {
            log.info("Normalized public problem numbers for {} rows", repaired);
        }
    }
}
