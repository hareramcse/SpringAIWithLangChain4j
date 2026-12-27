package com.hs.spring_ai_research.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Root URL → operator console; API docs remain at /swagger-ui.html. */
@Controller
public class RootController {

	@GetMapping("/")
	public String root() {
		return "redirect:/index.html";
	}
}
