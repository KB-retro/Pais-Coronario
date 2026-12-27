using System;
using System.Collections;
using System.Reflection;
using UnityEditor;
using UnityEditor.Build;
using UnityEditor.Build.Reporting;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace UnityAndroidPortingKit
{
    /// <summary>
    /// Adds an "AndroidPad" CustomController + Action mappings to every Rewired InputManager
    /// in both scenes AND prefabs so both Android physical gamepads (via JuegoActivity JNI bridge)
    /// and on-screen touch controls drive all Crow Country Rewired actions reliably on Android.
    /// Uses reflection so UnityProject (Boot-only, without Rewired_Core.dll) compiles cleanly.
    /// </summary>
    public class RewiredAndroidSceneProcessor : IProcessSceneWithReport, IPreprocessBuildWithReport
    {
        public int callbackOrder => 100;

        private const string ControllerName = "AndroidPad";

        // Axes 0..5 -> Rewired Action IDs: LX, LY, RX, RY, DPAD X, DPAD Y
        private static readonly int[] AxisActionIds = { 13, 14, 15, 16, 17, 18 };
        private static readonly string[] AxisNames = { "LX", "LY", "RX", "RY", "DPAD X", "DPAD Y" };

        // Buttons 0..14 -> Rewired Action IDs:
        // 0=Up(Y), 2=Down(A), 3=Left(X), 4=Right(B), 5=Start, 6=Middle(Select),
        // 7=R(R1), 8=L(L1), 9=R2, 10=L2, 11=L3, 12=R3, 20=CombatShoot, 21=CombatRaise, 22=CombatReload
        private static readonly int[] ButtonActionIds = { 0, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 20, 21, 22 };
        private static readonly string[] ButtonNames =
        {
            "Up Button", "Down Button", "Left Button", "Right Button",
            "Start Button", "Middle Button", "R Button", "L Button",
            "R2 Button", "L2 Button", "L3", "R3",
            "Combat Shoot", "Combat Raise", "Combat Reload"
        };

        public void OnPreprocessBuild(BuildReport report)
        {
            string[] guids = AssetDatabase.FindAssets("t:Prefab");
            for (int i = 0; i < guids.Length; i++)
            {
                string path = AssetDatabase.GUIDToAssetPath(guids[i]);
                if (string.IsNullOrEmpty(path) || !path.StartsWith("Assets/", StringComparison.Ordinal)) continue;
                var go = AssetDatabase.LoadAssetAtPath<GameObject>(path);
                if (go == null) continue;
                var comps = go.GetComponentsInChildren<MonoBehaviour>(true);
                bool modified = false;
                for (int c = 0; c < comps.Length; c++)
                {
                    var mb = comps[c];
                    if (mb != null && mb.GetType().FullName == "Rewired.InputManager")
                    {
                        try
                        {
                            EnsureAndroidPad(mb, path);
                            modified = true;
                        }
                        catch (Exception ex)
                        {
                            Debug.LogError($"[PaisCoronario] Failed to inject AndroidPad into prefab '{path}': {ex}");
                        }
                    }
                }
                if (modified)
                {
                    EditorUtility.SetDirty(go);
                }
            }
            AssetDatabase.SaveAssets();
        }

        public void OnProcessScene(Scene scene, BuildReport report)
        {
            var roots = scene.GetRootGameObjects();
            for (int r = 0; r < roots.Length; r++)
            {
                var comps = roots[r].GetComponentsInChildren<MonoBehaviour>(true);
                for (int c = 0; c < comps.Length; c++)
                {
                    var mb = comps[c];
                    if (mb == null) continue;
                    var t = mb.GetType();
                    if (t.FullName != "Rewired.InputManager") continue;
                    try
                    {
                        EnsureAndroidPad(mb, scene.name);
                    }
                    catch (Exception ex)
                    {
                        Debug.LogError($"[PaisCoronario] Failed to inject AndroidPad into Rewired InputManager in scene '{scene.name}': {ex}");
                    }
                }
            }
        }

        private static void EnsureAndroidPad(MonoBehaviour inputManager, string sceneName)
        {
            const BindingFlags anyInst = BindingFlags.Public | BindingFlags.NonPublic | BindingFlags.Instance;

            var userDataProp = inputManager.GetType().GetProperty("userData", anyInst);
            object userData = userDataProp != null ? userDataProp.GetValue(inputManager, null) : null;
            if (userData == null) return;

            var udType = userData.GetType();

            // Check if AndroidPad already exists
            var getCcByName = udType.GetMethod("GetCustomController", new[] { typeof(string) });
            object existing = getCcByName != null ? getCcByName.Invoke(userData, new object[] { ControllerName }) : null;
            if (existing != null) return;

            // Add new CustomController_Editor
            var addCc = udType.GetMethod("AddCustomController", Type.EmptyTypes);
            var getCcIds = udType.GetMethod("GetCustomControllerIds", Type.EmptyTypes);
            var getCcByIndex = udType.GetMethod("GetCustomController", new[] { typeof(int) });
            if (addCc == null || getCcIds == null || getCcByIndex == null) return;

            addCc.Invoke(userData, null);
            var ccIds = (int[])getCcIds.Invoke(userData, null);
            if (ccIds == null || ccIds.Length == 0) return;

            object cc = getCcByIndex.Invoke(userData, new object[] { ccIds.Length - 1 });
            if (cc == null) return;

            var ccType = cc.GetType();
            SetField(cc, "_name", ControllerName);
            SetField(cc, "_descriptiveName", ControllerName);

            var addAxis = ccType.GetMethod("AddAxis", Type.EmptyTypes);
            var addButton = ccType.GetMethod("AddButton", Type.EmptyTypes);
            if (addAxis == null || addButton == null) return;

            for (int i = 0; i < AxisActionIds.Length; i++) addAxis.Invoke(cc, null);
            for (int i = 0; i < ButtonActionIds.Length; i++) addButton.Invoke(cc, null);

            var getAxisIds = ccType.GetMethod("GetAxisElementIdentifierIds", Type.EmptyTypes);
            var getBtnIds = ccType.GetMethod("GetButtonElementIdentifierIds", Type.EmptyTypes);
            int[] axisElemIds = (int[])getAxisIds.Invoke(cc, null);
            int[] btnElemIds = (int[])getBtnIds.Invoke(cc, null);

            // Best-effort element names for debugging clarity
            var getElemId = ccType.GetMethod("GetElementIdentifier", new[] { typeof(int) });
            if (getElemId != null)
            {
                for (int i = 0; i < axisElemIds.Length && i < AxisNames.Length; i++)
                {
                    object el = getElemId.Invoke(cc, new object[] { axisElemIds[i] });
                    if (el != null) SetField(el, "_name", AxisNames[i]);
                }
                for (int i = 0; i < btnElemIds.Length && i < ButtonNames.Length; i++)
                {
                    object el = getElemId.Invoke(cc, new object[] { btnElemIds[i] });
                    if (el != null) SetField(el, "_name", ButtonNames[i]);
                }
            }

            int ccId = Convert.ToInt32(ccType.GetProperty("id", anyInst).GetValue(cc, null));

            // Create CustomController map for category 0, layout 0
            var createMap = udType.GetMethod("CreateCustomControllerMap", new[] { typeof(int), typeof(int), typeof(int) });
            var getMap = udType.GetMethod("GetCustomControllerMap", new[] { typeof(int), typeof(int), typeof(int) });
            if (createMap == null || getMap == null) return;

            createMap.Invoke(userData, new object[] { 0, ccId, 0 });
            object map = getMap.Invoke(userData, new object[] { 0, ccId, 0 });
            if (map == null) return;

            var mapType = map.GetType();
            var createElems = mapType.GetMethod("CreateElementsFromHardwareMap", new[] { ccType });
            if (createElems != null)
            {
                createElems.Invoke(map, new[] { cc });
            }

            // Map every element identifier to its Rewired actionId
            var aemsField = mapType.GetField("actionElementMaps", anyInst);
            var aems = aemsField != null ? aemsField.GetValue(map) as IList : null;
            int mapped = 0;
            if (aems != null)
            {
                for (int i = 0; i < aems.Count; i++)
                {
                    object aem = aems[i];
                    if (aem == null) continue;
                    var aemType = aem.GetType();
                    var eidProp = aemType.GetProperty("elementIdentifierId", anyInst);
                    var actProp = aemType.GetProperty("actionId", anyInst);
                    var enProp = aemType.GetProperty("enabled", anyInst);
                    if (eidProp == null || actProp == null) continue;

                    int eid = Convert.ToInt32(eidProp.GetValue(aem, null));
                    int targetAction = -1;
                    for (int k = 0; k < axisElemIds.Length && k < AxisActionIds.Length; k++)
                    {
                        if (axisElemIds[k] == eid) { targetAction = AxisActionIds[k]; break; }
                    }
                    if (targetAction < 0)
                    {
                        for (int k = 0; k < btnElemIds.Length && k < ButtonActionIds.Length; k++)
                        {
                            if (btnElemIds[k] == eid) { targetAction = ButtonActionIds[k]; break; }
                        }
                    }
                    if (targetAction >= 0)
                    {
                        actProp.SetValue(aem, targetAction, null);
                        if (enProp != null && enProp.CanWrite) enProp.SetValue(aem, true, null);
                        mapped++;
                    }
                }
            }

            // Attach AndroidPad to Player0 (any non-System player, e.g. id=0, id=1, "Player0", "Player")
            var playersField = udType.GetField("players", anyInst);
            var players = playersField != null ? playersField.GetValue(userData) as IList : null;
            bool attached = false;
            if (players != null)
            {
                for (int p = 0; p < players.Count; p++)
                {
                    object pe = players[p];
                    if (pe == null) continue;
                    var peType = pe.GetType();
                    string pname = peType.GetProperty("name", anyInst)?.GetValue(pe, null) as string;
                    int pid = Convert.ToInt32(peType.GetProperty("id", anyInst)?.GetValue(pe, null) ?? -1);
                    if (string.Equals(pname, "System", StringComparison.OrdinalIgnoreCase) || pid == 9999999) continue;

                    var startCcs = peType.GetProperty("startingCustomControllers", anyInst)?.GetValue(pe, null) as IList;
                    if (startCcs != null)
                    {
                        var itemType = startCcs.GetType().GetGenericArguments()[0];
                        object info = Activator.CreateInstance(itemType);
                        SetField(info, "_sourceId", ccId);
                        SetField(info, "_tag", ControllerName);
                        startCcs.Add(info);
                    }

                    var defMaps = peType.GetProperty("defaultCustomControllerMaps", anyInst)?.GetValue(pe, null) as IList;
                    if (defMaps != null)
                    {
                        var mapItemType = defMaps.GetType().GetGenericArguments()[0];
                        object mapping = Activator.CreateInstance(mapItemType);
                        SetField(mapping, "_enabled", true);
                        SetField(mapping, "_categoryId", 0);
                        SetField(mapping, "_layoutId", 0);
                        defMaps.Add(mapping);
                    }

                    attached = true;
                    break;
                }
            }

            Debug.Log($"[PaisCoronario] Injected Rewired CustomController '{ControllerName}' (id={ccId}, mapped={mapped}, attached={attached}) in scene '{sceneName}'.");
        }

        private static void SetField(object target, string fieldName, object value)
        {
            const BindingFlags anyInst = BindingFlags.Public | BindingFlags.NonPublic | BindingFlags.Instance;
            var f = target.GetType().GetField(fieldName, anyInst);
            if (f != null) f.SetValue(target, value);
        }
    }
}
