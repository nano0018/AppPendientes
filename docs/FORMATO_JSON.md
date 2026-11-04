# Formato del JSON de pendientes

Esto es lo que debe producir la sesión de Claude que clasifica los correos exportados de Outlook.
La app acepta el objeto completo o solo la lista `[...]`. Los campos que no reconozca los ignora.

```json
{
  "version": 1,
  "generadoEn": "2026-11-04T08:00:00-05:00",
  "pendientes": [
    {
      "id": "lote13-acta-parcial-3",
      "categoria": "Lote 13",
      "title": "Revisar acta parcial n.º 3 de obra",
      "detail": "La interventoría envió el acta para visto bueno.",
      "priority": "alta",
      "due": "2026-11-06",
      "remindAt": "2026-11-05T09:00:00-05:00",
      "status": "pendiente",
      "fuente": "Correo interventoría 03/11",
      "updatedAt": "2026-11-04T08:00:00-05:00"
    }
  ]
}
```

| Campo | Obligatorio | Valores | Notas |
|---|---|---|---|
| `id` | sí | texto | **Debe ser estable entre exportaciones**: el mismo asunto o hilo siempre produce el mismo id (p. ej. `lote13-acta-parcial-3`). Si cambia, la app lo trata como un pendiente nuevo y aparece duplicado. |
| `title` | sí | texto (≤ 140 car.) | |
| `categoria` | no | `Lote 13`, `Lote 12`, `Otros FENOGE` u otra | Una categoría nueva aparece como otra sección. Si no se indica, se usa `Otros FENOGE`. |
| `detail` | no | texto | Resumen corto. **No incluir el cuerpo del correo ni direcciones de correo.** |
| `priority` | no | `alta` / `media` / `baja` | Por defecto `media`. |
| `due` | no | `AAAA-MM-DD` | Fecha de vencimiento. |
| `remindAt` | no | ISO 8601, con o sin zona horaria | Hora exacta del aviso. Sin este campo, la app avisa a las 08:00 (se puede cambiar en Ajustes) del día anterior y del día del vencimiento. |
| `status` | no | `pendiente` / `hecho` | Ver "Estado" abajo. |
| `fuente` | no | texto | De dónde salió el pendiente (correo, reunión). |
| `updatedAt` | no | ISO 8601 | Solo informativo. |

## Estado: qué pasa al volver a importar

- Lo que marques como hecho en la app **sigue hecho**, aunque el siguiente JSON todavía lo traiga como `pendiente`.
- Si el JSON **cambia** el estado de un pendiente respecto a la importación anterior (por ejemplo, Claude ve un
  correo de cierre y lo pasa a `hecho`), la app toma ese cambio.
- Los pendientes que ya no vienen en el JSON no se borran de la app.
- Las tareas agregadas a mano en la app nunca se tocan.

## Publicación

1. Guarda el JSON (o cópialo al portapapeles) y cífralo:
   ```powershell
   pwsh -File scripts\Protect-Pendientes.ps1 -FromClipboard -Out "$env:OneDrive\Pendientes\pendientes.enc.json"
   ```
2. Deja siempre el mismo nombre de archivo en OneDrive: así el enlace compartido no cambia.
3. La app sincroniza al abrirse y cada ~2 horas, o cuando pulsas **Sincronizar**.

Por seguridad, si el archivo que llega por el enlace **no está cifrado**, la app lo rechaza.
