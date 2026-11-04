Attribute VB_Name = "ExportarCorreos"
Option Explicit

' =========================================================================
'  Exportar_FENOGE_30dias  (ejecución manual: Alt+F8)
'  Exporta Entrada + Salida de la cuenta dcifuentes@fenoge.gov.co de los
'  últimos 30 días (ventana móvil calculada al ejecutar) a un único CSV.
'  No guarda copias .msg de los correos.
'
'  No usa Restrict: ese filtro interpreta la fecha como texto según la
'  configuración regional y puede no devolver nada. En su lugar ordena cada
'  carpeta de la más reciente a la más antigua y se detiene al pasar de 30 días.
' =========================================================================

Private Const RUTA As String = "C:\FEN_TMP\"
Private Const ARCHIVO As String = "reporte_correos_cuenta_limpio.csv"
Private Const CUENTA As String = "dcifuentes@fenoge.gov.co"
Private Const DIAS As Long = 30

Public Sub Exportar_FENOGE_30dias()
    Dim objStore As Outlook.Store
    Dim objStoreCuenta As Outlook.Store
    Dim cuentas As String
    Dim fso As Object, csvFile As Object
    Dim fechaInicio As Date
    Dim nSalida As Long, nEntrada As Long

    fechaInicio = Now() - DIAS

    ' --- Localizar la cuenta institucional ---
    For Each objStore In Application.Session.Stores
        cuentas = cuentas & vbCrLf & "  - " & objStore.DisplayName
        If LCase(Trim(objStore.DisplayName)) = CUENTA Then
            Set objStoreCuenta = objStore
            Exit For
        End If
    Next objStore
    If objStoreCuenta Is Nothing Then
        MsgBox "No se encontró la cuenta " & CUENTA & "." & vbCrLf & _
               "Cuentas disponibles:" & cuentas, vbExclamation
        Exit Sub
    End If

    Set fso = CreateObject("Scripting.FileSystemObject")
    If Not fso.FolderExists(RUTA) Then fso.CreateFolder RUTA

    On Error Resume Next
    Set csvFile = fso.CreateTextFile(RUTA & ARCHIVO, True, True)
    If Err.Number <> 0 Then
        MsgBox "No se pudo crear " & RUTA & ARCHIVO & "." & vbCrLf & _
               "¿Está abierto en Excel? Ciérralo y vuelve a intentar." & vbCrLf & vbCrLf & _
               Err.Description, vbExclamation
        Exit Sub
    End If
    On Error GoTo 0

    csvFile.WriteLine "Fecha;Carpeta;De;Para;Asunto;Cuerpo"

    nSalida = ExportarCarpeta(objStoreCuenta.GetDefaultFolder(olFolderSentMail), "[SentOn]", fechaInicio, csvFile, "Salida")
    nEntrada = ExportarCarpeta(objStoreCuenta.GetDefaultFolder(olFolderInbox), "[ReceivedTime]", fechaInicio, csvFile, "Entrada")

    csvFile.Close
    MsgBox "Finalizado. Últimos " & DIAS & " días:" & vbCrLf & _
           "  Salida: " & nSalida & vbCrLf & _
           "  Entrada: " & nEntrada & vbCrLf & vbCrLf & _
           "Archivo: " & RUTA & ARCHIVO
End Sub

Private Function ExportarCarpeta(carpetaOutlook As Outlook.Folder, campoFecha As String, _
                                 fechaInicio As Date, csvFile As Object, carpeta As String) As Long
    Dim items As Outlook.Items
    Dim i As Long, n As Long
    Dim mail As Object
    Dim fechaMail As Date

    ' Mantener la misma referencia a Items: Sort solo aplica a ese objeto.
    Set items = carpetaOutlook.Items
    items.Sort campoFecha, True   ' más reciente primero

    n = 0
    For i = 1 To items.Count
        Set mail = items.Item(i)
        If TypeOf mail Is MailItem Then
            If carpeta = "Salida" Then
                fechaMail = mail.SentOn
            Else
                fechaMail = mail.ReceivedTime
            End If
            If fechaMail < fechaInicio Then Exit For   ' ya pasamos la ventana de 30 días

            csvFile.WriteLine Format(fechaMail, "yyyy-mm-dd hh:nn") & ";" & carpeta & ";" & _
                              LimpiarCampo(mail.SenderName) & ";" & _
                              LimpiarCampo(mail.To) & ";" & _
                              LimpiarCampo(mail.Subject) & ";" & _
                              LimpiarCampo(mail.Body)
            n = n + 1
        End If
    Next i
    ExportarCarpeta = n
End Function

' Quita saltos de línea, tabulaciones y ";" para no romper el CSV.
Private Function LimpiarCampo(ByVal texto As String) As String
    texto = Replace(texto, vbCrLf, " ")
    texto = Replace(texto, vbCr, " ")
    texto = Replace(texto, vbLf, " ")
    texto = Replace(texto, vbTab, " ")
    texto = Replace(texto, ";", ",")
    LimpiarCampo = Trim(texto)
End Function
