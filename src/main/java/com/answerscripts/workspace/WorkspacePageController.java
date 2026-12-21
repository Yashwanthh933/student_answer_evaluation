package com.answerscripts.workspace;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class WorkspacePageController {

    @GetMapping({"/app", "/app/"})
    public String workspace() {
        return "forward:/app/index.html";
    }
}
