// El asistente en un solo archivo. Lleva dentro ADB, las dos APK y los guiones: saca lo que ADB necesita a una carpeta temporal nueva,
// ejecuta la ventana dentro de este mismo proceso y al cerrar borra la carpeta. No pide permisos de administrador.
// C# 5: lo compila el csc.exe que trae Windows (armar.ps1).
using System;
using System.IO;
using System.Management.Automation;
using System.Management.Automation.Runspaces;
using System.Reflection;
using System.Text;
using System.Threading;
using System.Windows;

[assembly: AssemblyTitle("Instalar Multi Asistente")]
[assembly: AssemblyProduct("Multi Asistente")]
[assembly: AssemblyDescription("Asistente de instalación para teléfono y reloj. Proyecto personal y no oficial.")]

static class Arrancador
{
    static readonly Assembly Yo = Assembly.GetExecutingAssembly();

    static string Texto(string nombre)
    {
        using (StreamReader r = new StreamReader(Yo.GetManifestResourceStream(nombre), Encoding.UTF8)) return r.ReadToEnd();
    }

    static void Avisar(string texto) { MessageBox.Show(texto, "Multi Asistente", MessageBoxButton.OK, MessageBoxImage.Warning); }

    [STAThread]
    static int Main()
    {
        bool primero;
        using (Mutex uno = new Mutex(true, "MultiAsistente.Instalador", out primero))
        {
            if (!primero) { Avisar("El asistente ya está abierto.\nThe assistant is already open."); return 1; }
            string carpeta = Path.Combine(Path.GetTempPath(), "MultiAsistente-" + Guid.NewGuid().ToString("N"));
            try
            {
                Directory.CreateDirectory(carpeta);
                foreach (string n in Yo.GetManifestResourceNames())
                {
                    if (n.EndsWith(".ps1")) continue;
                    using (Stream de = Yo.GetManifestResourceStream(n)) using (FileStream a = File.Create(Path.Combine(carpeta, n))) de.CopyTo(a);
                }
                using (Runspace r = RunspaceFactory.CreateRunspace())
                {
                    r.ApartmentState = ApartmentState.STA; r.ThreadOptions = PSThreadOptions.UseCurrentThread; r.Open(); Runspace.DefaultRunspace = r;
                    using (PowerShell p = PowerShell.Create())
                    {
                        p.Runspace = r;
                        p.AddScript(Texto("asistente.ps1")).AddParameter("Base", carpeta).AddParameter("Lib", Texto("equipos.ps1"));
                        p.Invoke();
                    }
                }
                return 0;
            }
            catch (Exception ex) { Avisar("No se pudo abrir el asistente.\nThe assistant could not be opened.\n\n" + ex.Message); return 1; }
            finally
            {
                // ADB tarda un momento en soltar sus archivos.
                for (int i = 0; i < 10 && Directory.Exists(carpeta); i++) { try { Directory.Delete(carpeta, true); } catch (Exception) { Thread.Sleep(300); } }
            }
        }
    }
}
