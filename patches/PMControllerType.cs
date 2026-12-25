using HutongGames.PlayMaker;
using Rewired;

namespace com.sfbgames.playmaker
{
	// Android-patched: removed Steamworks dependency, uses Rewired controller detection
	public class PMControllerType : FsmStateAction
	{
		[Tooltip("Event to send if controller is PlayStation")]
		public FsmEvent isPlayStation;

		[Tooltip("Event to send if controller is not PlayStation")]
		public FsmEvent isOther;

		public override void OnEnter()
		{
			bool isPs = false;
			if (ReInput.isReady && ReInput.controllers.joystickCount > 0)
			{
				Rewired.Controller controller = ReInput.controllers.GetController(ControllerType.Joystick, 0);
				string name = controller != null ? controller.name : null;
				if (string.IsNullOrEmpty(name))
				{
					controller = ReInput.controllers.GetController(ControllerType.Joystick, 1);
					name = controller != null ? controller.name : null;
				}
				if (!string.IsNullOrEmpty(name))
				{
					string lower = name.ToLowerInvariant();
					if (lower.Contains("sony") || lower.Contains("dualshock") || lower.Contains("dualsense"))
					{
						isPs = true;
					}
				}
			}
			base.Fsm.Event(isPs ? isPlayStation : isOther);
		}
	}
}
