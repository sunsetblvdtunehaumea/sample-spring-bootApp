package com.sk.usermanager.user;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Server-rendered pages: /users, /users/new, /users/{id}/edit. */
@Controller
public class UserPageController {

    private static final int PAGE_SIZE = 10;

    private final UserService service;

    public UserPageController(UserService service) {
        this.service = service;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/users";
    }

    @GetMapping("/users")
    public String list(@RequestParam(required = false) String search,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "name") String sort,
                       @RequestParam(defaultValue = "asc") String dir,
                       Model model) {
        Page<UserDto> users = service.list(search, UserController.UserSorting.pageRequest(page, PAGE_SIZE, sort, dir));
        model.addAttribute("users", users);
        model.addAttribute("search", search == null ? "" : search);
        model.addAttribute("sort", users.getPageable().getSort().iterator().next().getProperty());
        model.addAttribute("dir", "desc".equalsIgnoreCase(dir) ? "desc" : "asc");
        model.addAttribute("nav", "users");
        return "users/list";
    }

    @GetMapping("/users/new")
    public String newForm(Model model) {
        model.addAttribute("user", new UserForm());
        model.addAttribute("nav", "users");
        return "users/form";
    }

    @GetMapping("/users/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("user", UserForm.from(service.get(id)));
        model.addAttribute("nav", "users");
        return "users/form";
    }

    @PostMapping("/users")
    public String create(@Valid @ModelAttribute("user") UserForm user, BindingResult result,
                         Model model, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            model.addAttribute("nav", "users");
            return "users/form";
        }
        service.create(user.toDto());
        redirect.addFlashAttribute("message", "User saved");
        return "redirect:/users";
    }

    @PostMapping("/users/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("user") UserForm user,
                         BindingResult result, Model model, RedirectAttributes redirect) {
        user.setId(id); // the id comes from the URL, never from the form fields
        if (result.hasErrors()) {
            model.addAttribute("nav", "users");
            return "users/form";
        }
        service.update(id, user.toDto());
        redirect.addFlashAttribute("message", "User saved");
        return "redirect:/users";
    }

    @PostMapping("/users/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        service.delete(id);
        redirect.addFlashAttribute("message", "User deleted");
        return "redirect:/users";
    }
}
