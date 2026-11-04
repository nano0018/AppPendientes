# Pendientes

Una app en Kotlin Multiplatform para **Android y Windows** que muestra los pendientes de trabajo y avisa de los
vencimientos. Los pendientes salen de los correos de Outlook. Como MS365 está restringido, el flujo es este:

```
Outlook (macro) → CSV de correos → chat de Claude (clasifica) → pendientes.json
   → scripts\Protect-Pendientes.ps1 (cifra con la clave pública) → OneDrive, enlace público
   → app (descarga, descifra con la clave privada, fusiona, programa los avisos)
```

El enlace público solo deja ver texto cifrado (RSA-OAEP-SHA256 + AES-256-GCM). Con el PC del trabajo se puede
cifrar, pero no descifrar.

## Puesta en marcha (una sola vez)

1. **Claves**: ejecuta `pwsh -File scripts\New-PendientesKeys.ps1`. Necesita PowerShell 7.4 o superior.
   - Deja `publica.pem` en `%USERPROFILE%\PendientesKeys`.
   - `privada.pem` se importa en la app, en **Ajustes → Clave privada**. Hazlo en el celular y en el PC. Después
     guárdala en un lugar seguro, fuera de OneDrive, y bórrala de la carpeta.
2. **Chat de Claude**: pide que genere el JSON con el formato de [docs/FORMATO_JSON.md](docs/FORMATO_JSON.md) y
   con ids estables.
3. **Publicar**: cifra el JSON con `scripts\Protect-Pendientes.ps1` y súbelo a OneDrive. Comparte el archivo como
   "cualquiera con el vínculo" y pega el enlace en **Ajustes → Enlace de OneDrive**.

Para el día a día: exportas, Claude clasifica, cifras con `Protect-Pendientes.ps1 -FromClipboard -Out <archivo en
OneDrive>` y la app sincroniza sola.

## Compilar

Necesitas JDK 21. Android Studio trae uno: usa el de `%USERPROFILE%\.jdks\jbr-21.0.11`, porque el JDK 25 no sirve
con Gradle 8.14.

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jbr-21.0.11"
.\gradlew.bat :shared:desktopTest            # tests (fusión, urgencia, avisos, OneDrive, cifrado con .NET)
.\gradlew.bat :desktopApp:run                # app de escritorio
.\gradlew.bat :desktopApp:packageMsi         # instalador MSI (en desktopApp\build\compose\binaries)
.\gradlew.bat :androidApp:assembleDebug      # APK (androidApp\build\outputs\apk\debug)
```

También se puede abrir la carpeta en Android Studio y ejecutar `androidApp` en el teléfono.

## Estructura

| Ruta | Contenido |
|---|---|
| `shared/src/commonMain` | Modelo, `Merger` (fusión), urgencia ("Necesita tu atención hoy"), cálculo de avisos, conversión de enlaces de OneDrive, almacén local y la UI Compose que comparten las dos apps |
| `shared/src/jvmCommonMain` | Descifrado (javax.crypto), descarga HTTP y escritura atómica, comunes a Android y Windows |
| `androidApp` | Avisos con AlarmManager, reprogramación al reiniciar, sincronización con WorkManager y clave guardada con Android Keystore |
| `desktopApp` | Ventana, icono en la bandeja con notificaciones de Windows y clave guardada con DPAPI |
| `scripts` | `New-PendientesKeys.ps1` y `Protect-Pendientes.ps1` |

## Limitaciones

- **Windows**: los avisos solo llegan si la app está abierta. Al cerrar la ventana la app queda en la bandeja; para
  salir del todo usa **Salir**. Los avisos que pasaron con la app cerrada no se repiten.
- **Android**: los avisos usan alarmas no exactas, así que pueden llegar con unos minutos de diferencia si el
  teléfono está ahorrando batería.
- La sincronización va en un solo sentido, del JSON a la app. Lo que marcas en el celular no pasa al PC ni al
  revés.
- El enlace de OneDrive personal (`1drv.ms`) se convierte con la API `shares` de OneDrive. Si Microsoft cambia ese
  mecanismo, pega un enlace de descarga directa o usa **Importar archivo…**.
