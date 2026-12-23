if [ "$1" = perf ]; then python3 ci/drive.py perf -before; fi
python3 ci/drive.py "$1"
