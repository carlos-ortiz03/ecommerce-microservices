package com.carlosortiz.ecommerce.auth.resource;

import com.carlosortiz.ecommerce.auth.service.GoogleLogin;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class LoginResource {

	private final GoogleLogin google;

	public LoginResource(GoogleLogin google) {
		this.google = google;
	}

	@GetMapping("/login")
	public String loginPage(@RequestParam(name = "google", required = false) String googleProblem, Model model) {
		model.addAttribute("googleEnabled", google.enabled());
		model.addAttribute("googleProblem", googleProblem);
		return "login";
	}

}
