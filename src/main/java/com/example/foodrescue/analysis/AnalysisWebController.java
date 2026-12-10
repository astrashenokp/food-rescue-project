package com.example.foodrescue.analysis;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import static com.example.foodrescue.common.FlashAttributes.ERROR;

@Controller
@RequestMapping("/analyses")
@PreAuthorize("isAuthenticated()")
public class AnalysisWebController {

    private static final String REDIRECT = "redirect:/analyses";
    private static final int PAGE_SIZE = 10;

    private final FoodPhotoAnalysisService analysisService;
    private final AnalysisUploadValidator uploadValidator;

    public AnalysisWebController(FoodPhotoAnalysisService analysisService,
                                 AnalysisUploadValidator uploadValidator) {
        this.analysisService = analysisService;
        this.uploadValidator = uploadValidator;
    }

    @GetMapping
    public String analyses(@RequestParam(defaultValue = "0") int page, Model model) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), PAGE_SIZE,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        model.addAttribute("maxUploadBytes", uploadValidator.maxBytes());
        model.addAttribute("maxFileSize", uploadValidator.maxFileSize());
        model.addAttribute("history", analysisService.history(null, pageable));
        return "analysis/index";
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String upload(@RequestParam(name = "file", required = false) MultipartFile file,
                         RedirectAttributes redirect) {
        try {
            uploadValidator.validate(file);
            AnalysisResponse result = analysisService.analyze(
                    file.getOriginalFilename(), file.getContentType(), file.getResource());
            redirect.addFlashAttribute("analysisResult", result);
        } catch (InvalidImageException ex) {
            redirect.addFlashAttribute(ERROR, ex.getMessage());
        }
        return REDIRECT;
    }
}
