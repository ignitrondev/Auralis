#ifndef MyAppVersion
  #define MyAppVersion "4.0.10"
#endif

[Setup]
AppId={{C87975FC-519A-4F7A-B93F-19D8A535CF53}
AppName=Orbiters
AppVersion={#MyAppVersion}
AppPublisher=IgnitronDev
AppPublisherURL=https://orbiters.ignitrondev.space
DefaultDirName={autopf}\Orbiters
DefaultGroupName=Orbiters
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
OutputDir=output
OutputBaseFilename=Orbiters-setup
SetupIconFile=..\assets\orbiters.ico
UninstallDisplayIcon={app}\orbiters.exe
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
CloseApplications=yes

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "..\target\release\orbiters.exe"; DestDir: "{app}"; Flags: ignoreversion

[Icons]
Name: "{group}\Orbiters"; Filename: "{app}\orbiters.exe"
Name: "{group}\Uninstall Orbiters"; Filename: "{uninstallexe}"
Name: "{autodesktop}\Orbiters"; Filename: "{app}\orbiters.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\orbiters.exe"; Description: "{cm:LaunchProgram,Orbiters}"; Flags: nowait postinstall skipifsilent
