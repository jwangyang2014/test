package com.intuit.agent.controller;

import com.intuit.agent.service.ProcedureService;
import com.intuit.agent.service.TaskService;
import com.intuit.agent.model.TaskStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class UIController {

    private final TaskService taskService;
    private final ProcedureService procedureService;

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("tasks", taskService.getAllTasks());
        model.addAttribute("hilTasks", taskService.getTasksByStatus(TaskStatus.HUMAN_IN_LOOP));
        model.addAttribute("procedures", procedureService.getAllProcedures());
        return "index";
    }
}
