using System;
using System.Collections.Generic;
using System.Linq;
using Mono.Cecil;

class Program {
    static int FixType(TypeDefinition t) {
        int fixedCount = 0;
        foreach (var m in t.Methods) {
            foreach (var ov in m.Overrides) {
                try {
                    var resolved = ov.DeclaringType.Resolve();
                    if (resolved != null && !resolved.IsInterface) {
                        var others = t.Methods.Where(x => x != m && x.Name == ov.Name && x.Parameters.Count == ov.Parameters.Count && x.IsVirtual && x.IsReuseSlot).ToList();
                        foreach (var other in others) {
                            other.IsNewSlot = true;
                            fixedCount++;
                        }
                    }
                } catch {}
            }
        }
        foreach (var nt in t.NestedTypes) fixedCount += FixType(nt);
        return fixedCount;
    }
    static void Main(string[] args) {
        string inPath = args[0];
        string outPath = args[1];
        var resolver = new DefaultAssemblyResolver();
        resolver.AddSearchDirectory("/plugins");
        resolver.AddSearchDirectory("/opt/unity/Editor/Data/Managed");
        resolver.AddSearchDirectory("/opt/unity/Editor/Data/Managed/UnityEngine");
        var rp = new ReaderParameters { AssemblyResolver = resolver };
        var asm = AssemblyDefinition.ReadAssembly(inPath, rp);
        int count = 0;
        foreach (var t in asm.MainModule.Types) count += FixType(t);
        asm.Write(outPath);
        Console.WriteLine("Fixed VTable conflicts: " + count);
    }
}
