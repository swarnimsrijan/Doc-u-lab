FROM grafana/grafana:13.3.3
COPY provisioning /etc/grafana/provisioning
COPY dashboards /var/lib/grafana/dashboards
COPY require-password.sh /usr/local/bin/require-password.sh
ENTRYPOINT ["/usr/local/bin/require-password.sh"]
