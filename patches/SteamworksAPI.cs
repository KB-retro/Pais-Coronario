using UnityEngine;
using com.sfbgames.general.promises;

namespace com.sfbgames.general.apis
{
	// Android stub: replaces Facepunch.Steamworks dependency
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
		public override bool IsLoggedIn() => false;
		public override bool IsLoggingIn() => false;
		public override IPromise<bool> LogIn() => Promise<bool>.Resolved(promisedValue: true);

		public override IPromise<bool> LoadAchievements()
		{
			_isReadyForAchievements = false;
			return Promise<bool>.Resolved(promisedValue: false);
		}

		public override IPromise<bool> SubmitAchievement(string id) => Promise<bool>.Resolved(promisedValue: false);
		public override bool IsAchievementComplete(string id) => false;
		public override IPromise<bool> ShowAchievements() => Promise<bool>.Resolved(promisedValue: false);
		public override IPromise<bool> ClearAchievement(string id) => Promise<bool>.Resolved(promisedValue: false);

		public override void ShowStorePage()
		{
			Application.OpenURL("https://store.steampowered.com/app/" + _fullGameID);
		}
	}
}
