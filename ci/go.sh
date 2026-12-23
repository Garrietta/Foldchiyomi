case $1 in update*) python3 ci/update.py;; *) python3 ci/drive.py "${1%b}";; esac
