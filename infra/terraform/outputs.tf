output "web_lb_domain" {
  description = "Public domain of the Web-tier load balancer (point DNS at this)."
  value       = ncloud_lb.web.domain
}

output "was_lb_domain" {
  description = "Private domain of the WAS-tier load balancer (see load-balancers.tf comment: not on the current nginx->WAS traffic path, provisioned to match the required diagram)."
  value       = ncloud_lb.was.domain
}

output "db_lb_domain" {
  description = "Private domain of the DB-tier load balancer."
  value       = ncloud_lb.db.domain
}

output "web_private_ips" {
  value = ncloud_server.web[*].private_ip
}

output "was_private_ips" {
  value = ncloud_server.was[*].private_ip
}

output "db_private_ip" {
  value = ncloud_server.db.private_ip
}

output "redis_private_domains" {
  description = "Private domain(s) of the Redis session store's node(s) (ncloud_redis.session.redis_server_list[*].private_domain) — set this as REDIS_HOST in architecture-template.env, same manual-wiring pattern already used for DB_HOST (this value isn't a Terraform-managed app secret, so it isn't injected automatically)."
  value       = ncloud_redis.session.redis_server_list[*].private_domain
}

output "bastion_public_ip" {
  description = "Public IP of the bastion host. Jenkins reaches WAS via: ssh -J <bastion-user>@<this-ip> <was-user>@<was-private-ip> (see infra/terraform/README.md)."
  value       = ncloud_server.bastion.public_ip
}

output "bootstrap_ssh_private_key" {
  description = "Private key for ncloud_login_key.main — emergency/initial root access only. Retrieve once, store in a password manager, then treat the Terraform state file itself as sensitive (it contains this key and the DB password in plaintext)."
  value       = ncloud_login_key.main.private_key
  sensitive   = true
}
