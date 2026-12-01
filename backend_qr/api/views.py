# views.py en Django
from rest_framework.views import APIView
from rest_framework.response import Response
from rest_framework import status
from django.utils import timezone
from .models import QrTokenRecord, User, QrUsageLog, QrUsageLog # Tu modelo de base de datos que almacena los tokens generados
from django.contrib.auth import authenticate
from django.contrib.auth import get_user_model
from django.contrib.auth.password_validation import validate_password
from django.core.exceptions import ValidationError
from django.core.cache import cache
from rest_framework.permissions import AllowAny
import time

User = get_user_model()

class CreateUserView(APIView):
    def post(self, request):
        rut = request.data.get("rut")
        password = request.data.get("password")
        
        if not rut or not password:
            return Response({"success": False, "message": "Faltan datos"}, status=status.HTTP_400_BAD_REQUEST)
            
        if User.objects.filter(rut=rut).exists():
            return Response({"success": False, "message": "El usuario ya existe"}, status=status.HTTP_400_BAD_REQUEST)

        # Validación de política de contraseña segura
        try:
            validate_password(password)
        except ValidationError as e:
            return Response(
                {"success": False, "message": " ".join(e.messages)},
                status=status.HTTP_400_BAD_REQUEST
            )
            
        try:
            # Usamos create_user pasando únicamente el rut y la contraseña (y campos opcionales si los requiere)
            User.objects.create_user(
                rut=rut,
                password=password,
                first_name="Usuario",
                last_name="Sistema"
            )
            
            return Response({
                "success": True, 
                "message": "Usuario creado con éxito en MySQL"
            }, status=status.HTTP_201_CREATED)
            
        except Exception as e:
            print("ERROR AL CREAR USUARIO:", str(e))
            return Response({
                "success": False, 
                "message": f"Error interno: {str(e)}"
            }, status=status.HTTP_500_INTERNAL_SERVER_ERROR)
        
class LoginView(APIView):
    MAX_ATTEMPTS = 5
    LOCKOUT_SECONDS = 30

    def post(self, request):
        rut = request.data.get("rut", "").strip()
        password = request.data.get("password", "")

        if not rut or not password:
            return Response(
                {"success": False, "message": "Ingresa RUT y contraseña."},
                status=status.HTTP_400_BAD_REQUEST
            )

        # Claves únicas en caché por RUT
        attempts_key = f"login_attempts_{rut}"
        lock_key = f"login_lock_{rut}"

        # 1. Verificar si la cuenta está bloqueada actualmente
        if cache.get(lock_key):
            return Response(
                {
                    "success": False,
                    "message": f"Demasiados intentos fallidos. Espera {self.LOCKOUT_SECONDS} segundos.",
                    "locked": True,
                    "retry_after": self.LOCKOUT_SECONDS
                },
                status=status.HTTP_429_TOO_MANY_REQUESTS
            )

        # 2. Validar credenciales
        user = authenticate(request, rut=rut, password=password)

        if user is not None:
            # Login exitoso: limpiamos el contador de intentos fallidos
            cache.delete(attempts_key)
            cache.delete(lock_key)
            return Response(
                {
                    "success": True,
                    "message": "Inicio de sesión exitoso",
                    "is_admin": user.is_staff,
                    "rut": user.rut
                },
                status=status.HTTP_200_OK
            )

        # 3. Login fallido: incrementamos intentos
        attempts = cache.get(attempts_key, 0) + 1

        if attempts >= self.MAX_ATTEMPTS:
            # Activamos el bloqueo por 3 segundos y reiniciamos el contador
            cache.set(lock_key, True, timeout=self.LOCKOUT_SECONDS)
            cache.delete(attempts_key)
            return Response(
                {
                    "success": False,
                    "message": f"Límite de {self.MAX_ATTEMPTS} intentos alcanzado. Bloqueado por {self.LOCKOUT_SECONDS} segundos.",
                    "locked": True,
                    "retry_after": self.LOCKOUT_SECONDS
                },
                status=status.HTTP_429_TOO_MANY_REQUESTS
            )

        # Guardamos el nuevo conteo de intentos fallidos
        cache.set(attempts_key, attempts, timeout=300)
        intentos_restantes = self.MAX_ATTEMPTS - attempts

        return Response(
            {
                "success": False,
                "message": f"Credenciales incorrectas. Te quedan {intentos_restantes} intento(s)."
            },
            status=status.HTTP_401_UNAUTHORIZED
        )

class QrUsageLogListView(APIView):
    def get(self, request):
        try:
            # Ordenamos por ID descendente (los más recientes primero)
            logs = QrUsageLog.objects.all().order_by('-id')
            
            data = []
            for log in logs:
                # Ajusta 'created_at' o 'timestamp' al nombre real de tu campo de fecha en QrUsageLog
                hora_formateada = (
                    log.created_at.strftime("%I:%M %p") 
                    if hasattr(log, 'created_at') and log.created_at 
                    else "Registrado"
                )
                
                data.append({
                    "id": str(log.id),
                    "rut": log.rut,
                    "time": hora_formateada,
                    "status": log.status
                })
                
            return Response(data, status=status.HTTP_200_OK)
            
        except Exception as e:
            return Response(
                {"success": False, "message": f"Error al obtener historial: {str(e)}"},
                status=status.HTTP_500_INTERNAL_SERVER_ERROR
            )

class ValidateQrView(APIView):
    permission_classes = [AllowAny]

    def post(self, request):
        # 1. Obtiene el valor enviado (soporta 'rut' o 'qr_data')
        raw_value = str(request.data.get("rut") or request.data.get("qr_data") or "").strip()

        if not raw_value:
            return Response(
                {"success": False, "message": "Código QR vacío."},
                status=status.HTTP_400_BAD_REQUEST
            )

        # 2. Elimina el prefijo "ACCESS_TOKEN_RUT:" si viene incluido
        if raw_value.startswith("ACCESS_TOKEN_RUT:"):
            rut_limpio = raw_value.replace("ACCESS_TOKEN_RUT:", "", 1).strip()
        elif ":" in raw_value:
            rut_limpio = raw_value.split(":", 1)[1].strip()
        else:
            rut_limpio = raw_value

        # 3. Busca el usuario en MySQL (considera con o sin guion si aplica)
        usuario = User.objects.filter(rut=rut_limpio).first()

        if usuario:
            # Registra el uso del QR (ajusta los campos según tu modelo de historial)
            QrUsageLog.objects.create(
                rut=usuario.rut,
                status="Validado Exitosamente"
            )
            return Response({
                "success": True,
                "rut": usuario.rut,
                "message": f"Acceso permitido para {usuario.rut}"
            }, status=status.HTTP_200_OK)

        return Response({
            "success": False,
            "message": "Usuario no registrado o QR inválido."
        }, status=status.HTTP_401_UNAUTHORIZED)