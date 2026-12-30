; Instalator na Windows z własnym wyglądem. Buduje go build.yml:
;   python desktop/installer/scale.py out-img
;   iscc /DVersion=0.3.5-beta /DApp=<folder aplikacji> /DImg=<folder obrazów> desktop/installer/FreeWave.iss
; Tła rysuje src/desktopTest/kotlin/InstallerArt.kt.
#ifndef Version
  #define Version "0.3.5-beta"
#endif

[Setup]
AppId={{6F0D6C1E-2B7A-4C58-9A53-0F3F7B1D9C42}
AppName=FreeWave
AppVersion={#Version}
AppVerName=FreeWave {#Version}
AppPublisher=FreeWave
AppPublisherURL=https://github.com/Enlvis/FreeWave
AppSupportURL=https://github.com/Enlvis/FreeWave/issues
DefaultDirName={localappdata}\Programs\FreeWave
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
; Jeden ekran startowy zamiast kilku stron kreatora.
DisableWelcomePage=no
DisableDirPage=yes
DisableProgramGroupPage=yes
DisableReadyPage=yes
DirExistsWarning=no
CloseApplications=no
WizardStyle=classic
WizardResizable=no
SetupIconFile=..\icon.ico
UninstallDisplayIcon={app}\FreeWave.exe
UninstallDisplayName=FreeWave
Compression=lzma2/max
SolidCompression=yes
OutputBaseFilename=FreeWave-{#Version}-windows
OutputDir=.

[Languages]
Name: "pl"; MessagesFile: "compiler:Languages\Polish.isl"

[Messages]
SetupWindowTitle=Instalator FreeWave

[Files]
Source: "{#Img}\*"; Flags: dontcopy
Source: "{#App}\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion

[Icons]
Name: "{autoprograms}\FreeWave"; Filename: "{app}\FreeWave.exe"
Name: "{autodesktop}\FreeWave"; Filename: "{app}\FreeWave.exe"; Check: WantsShortcut

[Code]
var
  Percent, Full: Integer;
  Back, Tick, Bar: TBitmapImage;
  Folder, Change, Action, TickArea, Hide, Leave: TLabel;
  Shortcut, Quiet, Aside, Ready: Boolean;
  Hook: Longword;

function GetDC(Window: HWND): LongWord; external 'GetDC@user32.dll stdcall';
function ReleaseDC(Window: HWND; DC: LongWord): Integer; external 'ReleaseDC@user32.dll stdcall';
function GetDeviceCaps(DC: LongWord; Index: Integer): Integer; external 'GetDeviceCaps@gdi32.dll stdcall';
function DwmSetWindowAttribute(Window: HWND; Kind: LongWord; var Value: Integer; Size: LongWord): Integer; external 'DwmSetWindowAttribute@dwmapi.dll stdcall delayload';

function SetWindowSubclass(Window: HWND; Proc, Id, Data: Longword): Boolean; external 'SetWindowSubclass@comctl32.dll stdcall';
function RemoveWindowSubclass(Window: HWND; Proc, Id: Longword): Boolean; external 'RemoveWindowSubclass@comctl32.dll stdcall';
function DefSubclassProc(Window: HWND; Msg, W, L: Longword): Longword; external 'DefSubclassProc@comctl32.dll stdcall';
function ScreenToClient(Window: HWND; var Where: TPoint): Boolean; external 'ScreenToClient@user32.dll stdcall';
function ShowWindow(Window: HWND; Command: Integer): Boolean; external 'ShowWindow@user32.dll stdcall';

function WantsShortcut: Boolean;
begin
  Result := Shortcut;
end;

{ Przelicza wymiar z projektu 760 x 440 na piksele tego ekranu. }
function Px(Value: Integer): Integer;
begin
  Result := Value * Percent div 100;
end;

procedure FindScale;
var
  DC: LongWord;
  Wanted: Integer;
begin
  DC := GetDC(0);
  Wanted := GetDeviceCaps(DC, 88) * 100 div 96;
  ReleaseDC(0, DC);
  Percent := 100;
  while (Percent < 200) and (Percent < Wanted) do Percent := Percent + 25;
end;

procedure Load(Image: TBitmapImage; Name: String);
var
  Path: String;
begin
  Path := Name + '-' + IntToStr(Percent) + '.bmp';
  if not FileExists(ExpandConstant('{tmp}\') + Path) then ExtractTemporaryFile(Path);
  Image.Bitmap.LoadFromFile(ExpandConstant('{tmp}\') + Path);
end;

function Picture(X, Y, W, H: Integer): TBitmapImage;
begin
  Result := TBitmapImage.Create(WizardForm);
  Result.Parent := WizardForm;
  Result.SetBounds(Px(X), Px(Y), Px(W), Px(H));
end;

function Caption(X, Y, W, H, Size: Integer; Text: String; Color: TColor): TLabel;
begin
  Result := TLabel.Create(WizardForm);
  Result.Parent := WizardForm;
  Result.AutoSize := False;
  Result.Transparent := True;
  Result.SetBounds(Px(X), Px(Y), Px(W), Px(H));
  Result.Font.Name := 'Segoe UI';
  Result.Font.Height := -Px(Size);
  Result.Font.Color := Color;
  Result.Caption := Text;
end;

procedure ShowFolder;
begin
  Folder.Caption := MinimizePathName(WizardForm.DirEdit.Text, Folder.Font, Folder.Width);
end;

procedure Continue(Sender: TObject);
begin
  WizardForm.NextButton.OnClick(WizardForm.NextButton);
end;

procedure FlipShortcut(Sender: TObject);
begin
  Shortcut := not Shortcut;
  if Shortcut then Load(Tick, 'tick-on') else Load(Tick, 'tick-off');
end;

procedure ChangeFolder(Sender: TObject);
var
  Dir: String;
begin
  Dir := ExtractFileDir(WizardForm.DirEdit.Text);
  if BrowseForFolder('Gdzie zainstalować FreeWave?', Dir, True) then
  begin
    { Zawsze osobny folder, bo aktualizacja czyści w nim stare pliki. }
    if CompareText(ExtractFileName(Dir), 'FreeWave') <> 0 then Dir := AddBackslash(Dir) + 'FreeWave';
    WizardForm.DirEdit.Text := Dir;
    ShowFolder;
  end;
end;

{ Okno nie ma belki systemu, więc górny pas udaje ją dla Windows i daje się przeciągać. }
function Drag(Window: HWND; Msg, W, L, Id, Data: Longword): Longword;
var
  Where: TPoint;
begin
  Result := DefSubclassProc(Window, Msg, W, L);
  if (Msg = $84) and (Result = 1) then
  begin
    Where.X := Smallint(L and $FFFF);
    Where.Y := Smallint((L shr 16) and $FFFF);
    if ScreenToClient(Window, Where) and (Where.Y < Px(40)) and (Where.X < Px(664)) then Result := 2;
  end;
end;

procedure MinimizeWindow(Sender: TObject);
begin
  ShowWindow(WizardForm.Handle, 6);
end;

procedure CloseWindow(Sender: TObject);
begin
  if WizardForm.CurPageID = wpFinished then
  begin
    { Krzyżyk na końcu tylko zamyka instalator, bez otwierania aplikacji. }
    Quiet := True;
    WizardForm.NextButton.OnClick(WizardForm.NextButton);
  end
  else WizardForm.CancelButton.OnClick(WizardForm.CancelButton);
end;

procedure Darken;
var
  Value: Integer;
begin
  try
    Value := 1;
    DwmSetWindowAttribute(WizardForm.Handle, 20, Value, 4);
    { Zaokrąglone rogi z cieniem w Windows 11. }
    Value := 2;
    DwmSetWindowAttribute(WizardForm.Handle, 33, Value, 4);
    Value := $33292B;
    DwmSetWindowAttribute(WizardForm.Handle, 34, Value, 4);
  except
  end;
end;

procedure InitializeWizard;
begin
  FindScale;
  { Cicha aktualizacja nie dokłada skrótu, którego ktoś wcześniej nie chciał. }
  Shortcut := not WizardSilent;
  Full := Px(320);
  WizardForm.BorderStyle := bsNone;
  Darken;
  WizardForm.Color := $130C0D;
  WizardForm.ClientWidth := Px(760);
  WizardForm.ClientHeight := Px(440);
  WizardForm.Position := poScreenCenter;
  WizardForm.OuterNotebook.Hide;
  WizardForm.InnerNotebook.Hide;
  WizardForm.Bevel.Hide;
  WizardForm.BeveledLabel.Hide;
  { Zwykłe przyciski stoją poza oknem, żeby Enter i Esc dalej działały. }
  WizardForm.NextButton.Top := Px(2000);
  WizardForm.BackButton.Top := Px(2000);
  WizardForm.CancelButton.Top := Px(2000);

  Back := Picture(0, 0, 760, 440);
  Load(Back, 'start');
  Tick := Picture(44, 322, 200, 24);
  Load(Tick, 'tick-on');
  Bar := Picture(44, 262, 0, 8);
  Load(Bar, 'bar');
  Bar.Hide;

  Action := Caption(44, 250, 196, 50, 10, '', clWhite);
  Action.Cursor := crHand;
  Action.OnClick := @Continue;
  TickArea := Caption(44, 318, 200, 32, 10, '', clWhite);
  TickArea.Cursor := crHand;
  TickArea.OnClick := @FlipShortcut;
  Folder := Caption(45, 384, 268, 22, 13, '', $B4ABB0);
  Change := Caption(318, 384, 60, 22, 13, 'Zmień', $B65CFF);
  Change.Cursor := crHand;
  Change.OnClick := @ChangeFolder;
  ShowFolder;

  Hide := Caption(664, 0, 48, 40, 10, '', clWhite);
  Hide.Hint := 'Minimalizuj';
  Hide.ShowHint := True;
  Hide.OnClick := @MinimizeWindow;
  Leave := Caption(712, 0, 48, 40, 10, '', clWhite);
  Leave.Hint := 'Zamknij';
  Leave.ShowHint := True;
  Leave.OnClick := @CloseWindow;
  Hook := CreateCallback(@Drag);
  SetWindowSubclass(WizardForm.Handle, Hook, 1, 0);
end;

{ Stara wersja czeka obok pod inną nazwą. Znika dopiero, gdy nowa jest cała, więc przerwana aktualizacja niczego nie psuje. }
function OldPart(Index: Integer): String;
begin
  case Index of
    0: Result := ExpandConstant('{app}\runtime');
    1: Result := ExpandConstant('{app}\app');
  else Result := ExpandConstant('{app}\FreeWave.exe');
  end;
end;

{ DelTree nie usuwa pojedynczych plików, a DeleteFile folderów. }
procedure Wipe(Path: String);
begin
  if DirExists(Path) then DelTree(Path, True, True, True) else DeleteFile(Path);
end;

procedure BringBack(Dirty: Boolean);
var
  Index: Integer;
begin
  for Index := 0 to 2 do
    if FileExists(OldPart(Index) + '.old') or DirExists(OldPart(Index) + '.old') then
    begin
      if Dirty then Wipe(OldPart(Index));
      RenameFile(OldPart(Index) + '.old', OldPart(Index));
    end;
end;

function PutAside: Boolean;
var
  Index: Integer;
begin
  Result := True;
  for Index := 0 to 2 do
    if Result and (FileExists(OldPart(Index)) or DirExists(OldPart(Index))) then
    begin
      Wipe(OldPart(Index) + '.old');
      Result := RenameFile(OldPart(Index), OldPart(Index) + '.old');
    end;
  if not Result then BringBack(False);
end;

procedure DeinitializeSetup;
var
  Code: Integer;
begin
  if Aside and not Ready then BringBack(True);
  { Nieudana aktualizacja otwiera z powrotem starą wersję. }
  if not Ready and (ExpandConstant('{param:RELAUNCH|no}') = 'yes') and FileExists(ExpandConstant('{localappdata}\Programs\FreeWave\FreeWave.exe')) then
    Exec(ExpandConstant('{localappdata}\Programs\FreeWave\FreeWave.exe'), '', '', SW_SHOWNORMAL, ewNoWait, Code);
  if Hook <> 0 then RemoveWindowSubclass(WizardForm.Handle, Hook, 1);
end;

{ Przed instalacją nie ma czego przerywać, więc krzyżyk zamyka okno bez pytania. }
procedure CancelButtonClick(Page: Integer; var Cancel, Confirm: Boolean);
begin
  Confirm := Page = wpInstalling;
end;

procedure CurPageChanged(Page: Integer);
var
  First: Boolean;
begin
  First := (Page <> wpInstalling) and (Page <> wpPreparing) and (Page <> wpFinished);
  Tick.Visible := First;
  TickArea.Visible := First;
  Folder.Visible := First;
  Change.Visible := First;
  Action.Visible := First or (Page = wpFinished);
  Bar.Visible := Page = wpInstalling;
  if Page = wpInstalling then Load(Back, 'busy');
  if Page = wpFinished then Load(Back, 'done');
end;

procedure CurInstallProgressChanged(Now, Total: Integer);
begin
  if Total > 0 then Bar.Width := Round(1.0 * Full * Now / Total);
end;

{ Działająca aplikacja trzyma swoje pliki, więc przed aktualizacją trzeba ją zamknąć. }
function PrepareToInstall(var NeedsRestart: Boolean): String;
var
  Code, Turn: Integer;
begin
  Result := '';
  { Zabity proces i antywirus trzymają pliki jeszcze przez chwilę, więc próbujemy do skutku, najwyżej pół minuty. }
  for Turn := 1 to 60 do
  begin
    if FileExists(ExpandConstant('{app}\FreeWave.exe')) then
      Exec(ExpandConstant('{sys}\taskkill.exe'), '/F /IM FreeWave.exe', '', SW_HIDE, ewWaitUntilTerminated, Code);
    Aside := PutAside;
    if Aside then exit;
    Sleep(500);
  end;
  Result := 'Inny program używa plików FreeWave. Zamknij go albo uruchom komputer ponownie i spróbuj jeszcze raz.';
end;

{ Aktualizacja uruchomiona z aplikacji otwiera ją z powrotem. }
procedure CurStepChanged(Step: TSetupStep);
var
  Code: Integer;
begin
  if Step = ssPostInstall then
  begin
    Ready := True;
    for Code := 0 to 2 do Wipe(OldPart(Code) + '.old');
  end;
  if (Step = ssDone) and (ExpandConstant('{param:RELAUNCH|no}') = 'yes') then
    Exec(ExpandConstant('{app}\FreeWave.exe'), '', ExpandConstant('{app}'), SW_SHOWNORMAL, ewNoWait, Code);
end;

function NextButtonClick(Page: Integer): Boolean;
var
  Code: Integer;
begin
  if (Page = wpFinished) and not WizardSilent and not Quiet then
    Exec(ExpandConstant('{app}\FreeWave.exe'), '', ExpandConstant('{app}'), SW_SHOWNORMAL, ewNoWait, Code);
  Result := True;
end;
