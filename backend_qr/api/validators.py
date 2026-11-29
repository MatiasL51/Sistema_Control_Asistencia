import re
from django.core.exceptions import ValidationError

class CustomPasswordValidator:
    def validate(self, password, user=None):
        if len(password) < 7:
            raise ValidationError("La contraseña debe tener al menos 7 caracteres.")
        if not re.search(r'[A-Z]', password):
            raise ValidationError("La contraseña debe incluir al menos una letra mayúscula.")
        if not re.search(r'\d', password):
            raise ValidationError("La contraseña debe incluir al menos un número.")
        if not re.search(r'[^A-Za-z0-9]', password):
            raise ValidationError("La contraseña debe incluir al menos un símbolo (ej. @, #, $, %, !).")

    def get_help_text(self):
        return "Tu contraseña debe tener al menos 7 caracteres, una mayúscula, un número y un símbolo."