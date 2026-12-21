using System;
using System.Reflection;
using System.Windows.Forms;

public static class ClientServiceTests
{
    public static void Run(string file)
    {
        var app = Assembly.LoadFrom(file);
        var type = app.GetType("NutDesk.ServiceManagement.NutServiceController", true);
        var parser = type.GetMethod("RootFromImagePath", BindingFlags.Static | BindingFlags.NonPublic);
        string[] paths = { @"""C:\Example\NutService\NutService.exe""", @"C:\Example\NutService\NutService.exe", @"""C:\Program Files\NutDesk\service\NutService.exe"" -arg", @"D:\Other\wrong.exe", "relative.exe", "\"unterminated" };
        string[] expected = { @"C:\Example\NutService", @"C:\Example\NutService", @"C:\Program Files\NutDesk\service", null, null, null };
        for (int i=0; i<paths.Length; i++)
            if ((string)parser.Invoke(null,new object[]{paths[i]}) != expected[i]) throw new Exception("Service path parsing failed: "+paths[i]);
        using (var form=(Form)Activator.CreateInstance(app.GetType("NutDesk.MainForm",true)))
        {
            var flags=BindingFlags.Instance|BindingFlags.NonPublic;
            form.GetType().GetMethod("BuildServiceMenu",flags).Invoke(form,null);
            foreach(var name in new[]{"serviceMenu","serviceStatus","serviceStart","serviceStop","serviceRestart","serviceInstall","serviceLogs"})
                if(form.GetType().GetField(name,flags).GetValue(form)==null) throw new Exception("Missing service menu control: "+name);
            form.GetType().GetField("serviceOperationPending",flags).SetValue(form,true);
            form.GetType().GetMethod("RefreshServiceMenu",flags).Invoke(form,null);
            foreach(var name in new[]{"serviceStart","serviceStop","serviceRestart","serviceInstall"})
                if(((ToolStripMenuItem)form.GetType().GetField(name,flags).GetValue(form)).Enabled) throw new Exception("Concurrent service action allowed: "+name);
        }
        Console.WriteLine("PASS: registered service path parsing; menu controls; operation concurrency guard. No real service was changed.");
    }
}
