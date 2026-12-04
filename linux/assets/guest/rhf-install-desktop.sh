#!/bin/bash
# Dijalankan DI DALAM Kali: bash /root/rhf-install-desktop.sh
# Belum diverifikasi: nama paket kali-desktop-xfce dan perilaku vncserver di dalam proot.
set -e
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y kali-desktop-xfce tigervnc-standalone-server tigervnc-common dbus-x11
mkdir -p /root/.vnc
cat > /root/.vnc/xstartup <<'XEOF'
#!/bin/sh
unset SESSION_MANAGER DBUS_SESSION_BUS_ADDRESS
exec dbus-launch --exit-with-session startxfce4
XEOF
chmod +x /root/.vnc/xstartup
echo "Desktop terpasang. Atur sandi: vncpasswd"
echo "Mulai: vncserver -localhost yes -geometry 1280x720 :1   (tampilan di aplikasi belum tersedia, lihat README)"
