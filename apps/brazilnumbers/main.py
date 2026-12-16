import random

from kivy.app import App
from kivy.core.text import LabelBase
from kivy.metrics import dp
from kivy.uix.boxlayout import BoxLayout
from kivy.uix.button import Button
from kivy.uix.label import Label
from kivy.uix.scrollview import ScrollView


DDD_WEIGHTS = {
    "11": 38.0,
    "21": 14.0,
    "61": 9.0,
    "31": 8.0,
    "71": 7.0,
    "81": 5.0,
    "51": 4.0,
    "85": 4.0,
    "41": 3.5,
    "48": 3.0,
    "62": 2.5,
    "19": 2.5,
    "27": 2.0,
    "12": 2.0,
    "91": 1.5,
    "98": 1.5,
    "47": 1.5,
    "92": 1.0,
    "84": 1.0,
    "79": 1.0,
}


def generate_numbers(count=20):
    """Generate unique Brazilian mobile-format test numbers."""
    if count < 1:
        return []

    ddds = tuple(DDD_WEIGHTS)
    weights = tuple(DDD_WEIGHTS.values())
    numbers = set()

    while len(numbers) < count:
        ddd = random.choices(ddds, weights=weights, k=1)[0]
        subscriber = f"{random.randrange(100_000_000):08d}"
        numbers.add(f"+55 {ddd} 9 {subscriber}")

    return sorted(numbers)


class BrazilNumberApp(App):
    def build(self):
        self.title = "Brazil Numbers"

        try:
            LabelBase.register(
                name="PersianFont",
                fn_regular="NotoNaskhArabic-Regular.ttf",
            )
            button_font = "PersianFont"
        except Exception:
            button_font = "Roboto"

        root = BoxLayout(
            orientation="vertical",
            padding=dp(14),
            spacing=dp(10),
        )

        self.generate_button = Button(
            text="تولید ۲۰ شماره",
            font_name=button_font,
            font_size=dp(21),
            size_hint=(1, None),
            height=dp(58),
            background_normal="",
            background_color=(0.08, 0.48, 0.35, 1),
            color=(1, 1, 1, 1),
        )
        self.generate_button.bind(on_release=self.on_generate)

        scroll = ScrollView(
            do_scroll_x=False,
            bar_width=dp(4),
        )
        self.output_label = Label(
            text="برای تولید شماره‌ها، دکمه را لمس کنید.",
            font_name="Roboto",
            font_size=dp(17),
            halign="center",
            valign="top",
            color=(0.12, 0.12, 0.12, 1),
            size_hint=(1, None),
            padding=(dp(4), dp(12)),
        )
        self.output_label.bind(
            width=self._update_text_width,
            texture_size=self._update_label_height,
        )
        scroll.add_widget(self.output_label)

        root.add_widget(self.generate_button)
        root.add_widget(scroll)
        return root

    def _update_text_width(self, label, width):
        label.text_size = (max(0, width - dp(8)), None)

    def _update_label_height(self, label, texture_size):
        label.height = texture_size[1] + dp(24)

    def on_generate(self, _button):
        self.output_label.text = "\n".join(generate_numbers(20))


if __name__ == "__main__":
    BrazilNumberApp().run()
