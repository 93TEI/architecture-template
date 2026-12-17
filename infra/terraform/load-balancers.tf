# --- Web tier LB (Public) --------------------------------------------
# Internet -> this LB -> nginx x2 (port 80). This is the one LB in the
# diagram that is actually load-balancing live traffic in the current
# design: nginx itself does the Web->WAS hop via its own upstream block
# (deploy/nginx/architecture-template.conf), not through the WAS LB below.

resource "ncloud_lb" "web" {
  name           = "${var.project_name}-lb-web"
  network_type   = "PUBLIC"
  type           = "APPLICATION"
  subnet_no_list = [ncloud_subnet.loadb_public.subnet_no]
}

resource "ncloud_lb_target_group" "web" {
  vpc_no         = ncloud_vpc.main.vpc_no
  name           = "${var.project_name}-tg-web"
  port           = 80
  protocol       = "HTTP"
  target_type    = "VSVR"
  algorithm_type = "RR"

  health_check {
    protocol    = "HTTP"
    port        = 80
    url_path    = "/"
    http_method = "GET"
  }
}

resource "ncloud_lb_listener" "web" {
  load_balancer_no = ncloud_lb.web.load_balancer_no
  protocol         = "HTTP"
  port             = 80
  target_group_no  = ncloud_lb_target_group.web.target_group_no
}

resource "ncloud_lb_target_group_attachment" "web" {
  target_group_no = ncloud_lb_target_group.web.target_group_no
  target_no_list  = ncloud_server.web[*].instance_no
}

# --- WAS tier LB (Private) ---------------------------------------------
# AGENTS.md section 5 puts a LB in front of every tier, including WAS.
# In THIS stack's actual traffic path nginx reaches WAS directly via its
# own upstream block (passive-health-check failover, see
# deploy/nginx/architecture-template.conf) — the WAS LB below is
# provisioned to match the required diagram and to give any caller other
# than this specific nginx config (a future second Web-tier variant, an
# internal admin tool, etc.) a stable private entrypoint to the WAS
# tier. If nginx is later pointed at this LB instead of the WAS
# instances directly, nginx's own passive-failover logic becomes
# redundant with the LB's health checking — a design decision to make
# explicitly if that change is ever made, not a bug in either config.

resource "ncloud_lb" "was" {
  name           = "${var.project_name}-lb-was"
  network_type   = "PRIVATE"
  type           = "APPLICATION"
  subnet_no_list = [ncloud_subnet.loadb_private.subnet_no]
}

resource "ncloud_lb_target_group" "was" {
  vpc_no         = ncloud_vpc.main.vpc_no
  name           = "${var.project_name}-tg-was"
  port           = 8081
  protocol       = "HTTP"
  target_type    = "VSVR"
  algorithm_type = "RR"

  health_check {
    protocol    = "HTTP"
    port        = 8081
    url_path    = "/actuator/health"
    http_method = "GET"
  }
}

resource "ncloud_lb_listener" "was" {
  load_balancer_no = ncloud_lb.was.load_balancer_no
  protocol         = "HTTP"
  port             = 8081
  target_group_no  = ncloud_lb_target_group.was.target_group_no
}

resource "ncloud_lb_target_group_attachment" "was" {
  target_group_no = ncloud_lb_target_group.was.target_group_no
  target_no_list  = ncloud_server.was[*].instance_no
}

# --- DB tier LB (Private) -----------------------------------------------
# AGENTS.md explicitly puts a LB in front of the DB tier too. With a
# single MariaDB instance (replication/clustering is out of scope for
# this reference stack, see README's scope notes) this LB has limited
# practical value today — it does not provide HA, since there's only one
# backend to route to — but it keeps the DB tier's network address
# stable behind an LB from day one, so adding read replicas later is a
# target-group change, not an app/WAS reconfiguration.
# MariaDB is not HTTP, so this LB must be type=NETWORK (TCP), not
# APPLICATION — confirmed via the provider docs: APPLICATION only
# accepts HTTP/HTTPS target-group protocols.

resource "ncloud_lb" "db" {
  name           = "${var.project_name}-lb-db"
  network_type   = "PRIVATE"
  type           = "NETWORK"
  subnet_no_list = [ncloud_subnet.loadb_private.subnet_no]
}

resource "ncloud_lb_target_group" "db" {
  vpc_no         = ncloud_vpc.main.vpc_no
  name           = "${var.project_name}-tg-db"
  port           = 3306
  protocol       = "TCP"
  target_type    = "VSVR"
  algorithm_type = "RR"

  health_check {
    protocol = "TCP"
    port     = 3306
  }
}

resource "ncloud_lb_listener" "db" {
  load_balancer_no = ncloud_lb.db.load_balancer_no
  protocol         = "TCP"
  port             = 3306
  target_group_no  = ncloud_lb_target_group.db.target_group_no
}

resource "ncloud_lb_target_group_attachment" "db" {
  target_group_no = ncloud_lb_target_group.db.target_group_no
  target_no_list  = [ncloud_server.db.instance_no]
}
