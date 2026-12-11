package com.example.foodrescue.lot;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

class LotPages {

    private final Page page;

    LotPages(Page page) {
        this.page = page;
    }

    void openList() {
        page.navigate("/lots");
    }

    void openCreateForm() {
        page.navigate("/lots/new");
    }

    void fillForm(String title) {
        LocalDateTime from = LocalDateTime.now(ZoneId.of("Europe/Kyiv")).plusHours(2).truncatedTo(ChronoUnit.MINUTES);
        field("Назва").fill(title);
        field("Категорія").selectOption("BAKERY");
        field("Продукт").first().fill("Хліб");
        field("Кількість").first().fill("5");
        field("Одиниця").first().selectOption("KG");
        field("Загальна вага, кг").fill("5");
        field("Зберігання").selectOption("ROOM");
        field("Адреса самовивозу").fill("Київ, вул. Хлібна, 1");
        if (!field("Широта").isVisible()) {
            page.locator(".coordinate-fields summary").click();
        }
        field("Широта").fill("50.45");
        field("Довгота").fill("30.52");
        field("Самовивіз з").fill(from.toString());
        field("Самовивіз до").fill(from.plusHours(2).toString());
    }

    void submit() {
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Створити")).click();
    }

    Locator rowWithTitle(String title) {
        return page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(title));
    }

    Locator successMessage() {
        return page.getByText("Лот створено як чернетку.");
    }

    Locator heading() {
        return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("Лоти").setExact(true));
    }

    Locator createButton() {
        return page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Додати лот"));
    }

    private Locator field(String label) {
        return page.getByLabel(label, new Page.GetByLabelOptions().setExact(true));
    }
}
