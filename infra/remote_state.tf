# Rede e security group do cluster EKS, publicados nos outputs do oficina-fase4-infra-k8s: o RDS nasce na mesma VPC
# e só aceita conexões vindas do cluster.
data "terraform_remote_state" "infra_k8s" {
  backend = "s3"

  config = {
    bucket = var.infra_state_bucket
    key    = var.infra_state_key
    region = var.aws_region
  }
}
