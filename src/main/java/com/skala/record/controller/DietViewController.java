package com.skala.record.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;

@Controller
public class DietViewController {

    @GetMapping("/")
    public String index(Model model) {
        LocalDate now = LocalDate.now();
        
        // 올바른 Model 데이터 추가 방식
        model.addAttribute("currentYear", now.getYear());
        model.addAttribute("currentMonth", now.getMonthValue());

        return "index"; // templates/index.html 반환
    }

    @GetMapping("/report")
    public String report(Model model) {
        LocalDate now = LocalDate.now();
        model.addAttribute("currentYear", now.getYear());
        model.addAttribute("currentMonth", now.getMonthValue());
        return "report"; // templates/report.html 반환
    }

    @GetMapping("/pushbullet/test")
    public String pushbulletTest() {
        return "pushbullet-test";
    }

    @GetMapping("/meal-analysis")
    public String mealAnalysis() {
        return "meal-analysis";
    }
        
}
