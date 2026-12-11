@echo off
cd /d "%~dp0"
if defined VIRTUAL_ENV (
    echo A virtual environment is active. Deactivating now...
    call deactivate
) else (
    echo No virtual environment is currently active.
)
python -m pip install psutil
echo Launching updater...
if exist "installer_and_updater.py" (
    python installer_and_updater.py --update-check --relaunch "start-window.bat"
) else (
    echo Updater not found!
)

cd pc_app

echo [Media Centre] Starting (windowed mode)...

REM Pre-compile Python for faster loading from HDD
python -m compileall -q "%~dp0" >nul 2>&1

REM Create and activate virtual environment to prevent package collisions
if not exist "%~dp0venv\Scripts\activate.bat" (
    echo Creating virtual environment...
    python -m venv "%~dp0venv"
)
call "%~dp0venv\Scripts\activate.bat"

python -m pip install --upgrade pip --no-cache-dir
python -m pip install -r requirements.txt --no-cache-dir

REM Start the app in a normal window (not fullscreened and not always on top)
cd /d "%~dp0pc_app"
python main.py --windowed

cd ..
if defined VIRTUAL_ENV (
    echo A virtual environment is active. Deactivating now...
    call deactivate
) else (
    echo No virtual environment is currently active.
)
