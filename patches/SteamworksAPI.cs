using UnityEngine;
using com.sfbgames.general.promises;

namespace com.sfbgames.general.apis
{
	// Android implementation: bridges Steamworks achievements to es.kbretro.paiscoronario.Logros
	public class SteamworksAPI : AbstractAPI
	{
		private uint _fullGameID;
		private uint _demoID;

		public SteamworksAPI(uint fullGameID, uint demoID = 0u)
		{
			_fullGameID = fullGameID;
			_demoID = demoID;
		}

		public override void OnSuspend(bool paused) { }
		public override bool IsLoggedIn() => true;
		public override bool IsLoggingIn() => false;
		public override IPromise<bool> LogIn() => Promise<bool>.Resolved(promisedValue: true);

		public override IPromise<bool> LoadAchievements()
		{
			_isReadyForAchievements = true;
			return Promise<bool>.Resolved(promisedValue: true);
		}

		public override IPromise<bool> SubmitAchievement(string id)
		{
#if UNITY_ANDROID && !UNITY_EDITOR
			try
			{
				using (var cls = new AndroidJavaClass("es.kbretro.paiscoronario.Logros"))
				{
					bool ok = cls.CallStatic<bool>("desbloquearDesdeUnity", id ?? "");
					return Promise<bool>.Resolved(promisedValue: ok);
				}
			}
			catch (System.Exception) { }
#endif
			return Promise<bool>.Resolved(promisedValue: false);
		}

		public override bool IsAchievementComplete(string id)
		{
#if UNITY_ANDROID && !UNITY_EDITOR
			try
			{
				using (var cls = new AndroidJavaClass("es.kbretro.paiscoronario.Logros"))
				{
					return cls.CallStatic<bool>("estaDesbloqueado", id ?? "");
				}
			}
			catch (System.Exception) { }
#endif
			return false;
		}

		public override IPromise<bool> ShowAchievements()
		{
#if UNITY_ANDROID && !UNITY_EDITOR
			try
			{
				using (var unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
				using (var activity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
				{
					activity.Call("abrirLogrosDesdeUnity");
					return Promise<bool>.Resolved(promisedValue: true);
				}
			}
			catch (System.Exception) { }
#endif
			return Promise<bool>.Resolved(promisedValue: false);
		}

		public override IPromise<bool> ClearAchievement(string id)
		{
#if UNITY_ANDROID && !UNITY_EDITOR
			try
			{
				using (var cls = new AndroidJavaClass("es.kbretro.paiscoronario.Logros"))
				{
					bool ok = cls.CallStatic<bool>("limpiarDesdeUnity", id ?? "");
					return Promise<bool>.Resolved(promisedValue: ok);
				}
			}
			catch (System.Exception) { }
#endif
			return Promise<bool>.Resolved(promisedValue: false);
		}

		public override void ShowStorePage()
		{
			Application.OpenURL("https://store.steampowered.com/app/" + _fullGameID);
		}
	}
}
