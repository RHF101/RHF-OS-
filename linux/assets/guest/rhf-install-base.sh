#!/bin/bash
# Dijalankan DI DALAM Kali (terminal aplikasi): bash /root/rhf-install-base.sh
set -e
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y sudo nano vim git openssh-client openssh-server python3 python3-pip build-essential curl ca-certificates procps iproute2
echo "Paket dasar terpasang."
