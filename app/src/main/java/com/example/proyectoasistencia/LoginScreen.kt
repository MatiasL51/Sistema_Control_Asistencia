package com.example.proyectoasistencia

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import retrofit2.HttpException

@Composable
fun LoginScreen(
    onLoginSuccess: (isAdmin: Boolean, userRut: String) -> Unit
) {
    val rojoPrincipal = Color(0xFFD32F2F)

    // Estados de los campos de entrada
    var rut by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    // Estados de red y mensajes
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Estados para el límite de 5 intentos y bloqueo de 30 segundos
    val maxIntentos = 5
    val duracionBloqueoSegundos = 30
    var failedAttempts by remember { mutableStateOf(0) }
    var lockoutSecondsRemaining by remember { mutableStateOf(0) }
    val isLockedOut = lockoutSecondsRemaining > 0

    val coroutineScope = rememberCoroutineScope()

    // Cuenta regresiva segundo a segundo mientras el bloqueo esté activo
    LaunchedEffect(lockoutSecondsRemaining) {
        if (lockoutSecondsRemaining > 0) {
            delay(1000L)
            lockoutSecondsRemaining -= 1
            if (lockoutSecondsRemaining == 0) {
                failedAttempts = 0
                errorMessage = null
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Ícono superior institucional
            Icon(
                imageVector = Icons.Default.QrCodeScanner,
                contentDescription = "Logo Control de Asistencia",
                tint = rojoPrincipal,
                modifier = Modifier.size(72.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Control de Asistencia",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = rojoPrincipal
            )

            Text(
                text = "Inicia sesión con tu RUT",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Campo de RUT (filtra automáticamente solo números y K/k)
            OutlinedTextField(
                value = rut,
                onValueChange = {
                    rut = it.filter { char -> char.isDigit() || char == 'k' || char == 'K' }
                    if (!isLockedOut) errorMessage = null
                },
                label = { Text("RUT (sin puntos ni guión)") },
                placeholder = { Text("Ej: 123456789") },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Person, contentDescription = null)
                },
                enabled = !isLoading && !isLockedOut,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = rojoPrincipal,
                    focusedLabelColor = rojoPrincipal,
                    cursorColor = rojoPrincipal
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Campo de Contraseña con botón para mostrar/ocultar
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    if (!isLockedOut) errorMessage = null
                },
                label = { Text("Contraseña") },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Lock, contentDescription = null)
                },
                trailingIcon = {
                    val icon = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(imageVector = icon, contentDescription = "Mostrar u ocultar contraseña")
                    }
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                enabled = !isLoading && !isLockedOut,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = rojoPrincipal,
                    focusedLabelColor = rojoPrincipal,
                    cursorColor = rojoPrincipal
                )
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Botón principal de Iniciar Sesión con estado de carga y bloqueo
            Button(
                onClick = {
                    if (isLockedOut) return@Button

                    if (rut.isBlank() || password.isBlank()) {
                        errorMessage = "Por favor ingresa tu RUT y contraseña."
                        return@Button
                    }

                    if (rut.length < 7) {
                        errorMessage = "El RUT ingresado debe tener al menos 7 caracteres."
                        return@Button
                    }

                    isLoading = true
                    errorMessage = null

                    coroutineScope.launch {
                        try {
                            val request = LoginRequest(rut = rut, password = password)
                            val response = RetrofitClient.apiService.login(request)
                            isLoading = false

                            if (response.success) {
                                // Éxito: reiniciamos contadores y navegamos según el rol
                                failedAttempts = 0
                                lockoutSecondsRemaining = 0
                                onLoginSuccess(response.isAdmin ?: false, rut)
                            } else {
                                failedAttempts += 1
                                if (failedAttempts >= maxIntentos) {
                                    lockoutSecondsRemaining = duracionBloqueoSegundos
                                    errorMessage = "Superaste los $maxIntentos intentos. Bloqueado por $duracionBloqueoSegundos segundos."
                                } else {
                                    val restantes = maxIntentos - failedAttempts
                                    errorMessage = "${response.message ?: "Credenciales incorrectas."} Te quedan $restantes intento(s)."
                                }
                            }
                        } catch (e: HttpException) {
                            isLoading = false
                            val errorBody = e.response()?.errorBody()?.string()

                            if (e.code() == 429) {
                                // El servidor Django activó el bloqueo HTTP 429
                                failedAttempts = maxIntentos
                                val segundosServidor = extraerSegundosBloqueo(errorBody) ?: duracionBloqueoSegundos
                                lockoutSecondsRemaining = segundosServidor
                                errorMessage = "Cuenta bloqueada temporalmente. Intenta en ${segundosServidor}s."
                            } else if (e.code() == 401 || e.code() == 400) {
                                failedAttempts += 1
                                if (failedAttempts >= maxIntentos) {
                                    lockoutSecondsRemaining = duracionBloqueoSegundos
                                    errorMessage = "Has superado los $maxIntentos intentos. Bloqueado por $duracionBloqueoSegundos segundos."
                                } else {
                                    val restantes = maxIntentos - failedAttempts
                                    errorMessage = "RUT o contraseña incorrectos. Te quedan $restantes intento(s)."
                                }
                            } else {
                                errorMessage = "Error del servidor (${e.code()})."
                            }
                        } catch (e: Exception) {
                            isLoading = false
                            errorMessage = "Error de conexión con el servidor: ${e.localizedMessage}"
                        }
                    }
                },
                enabled = !isLoading && !isLockedOut,
                colors = ButtonDefaults.buttonColors(
                    containerColor = rojoPrincipal,
                    contentColor = Color.White,
                    disabledContainerColor = Color.Gray,
                    disabledContentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else if (isLockedOut) {
                    Text(
                        text = "Bloqueado (${lockoutSecondsRemaining}s)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "Iniciar Sesión",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Mensaje de alerta, intentos restantes o estado de bloqueo
            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

// Función auxiliar para leer "locked_seconds" si Django devuelve HTTP 429
private fun extraerSegundosBloqueo(errorBody: String?): Int? {
    if (errorBody.isNullOrBlank()) return null
    return try {
        val json = JSONObject(errorBody)
        if (json.has("locked_seconds")) json.getInt("locked_seconds") else null
    } catch (e: Exception) {
        null
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun LoginScreenPreview() {
    MaterialTheme {
        LoginScreen(onLoginSuccess = { _, _ -> })
    }
}