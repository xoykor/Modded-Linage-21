// SPDX-License-Identifier: GPL-2.0
/*
 * Exynos 9610 Safe Undervolt Sysfs Interface (/sys/kernel/exynos_uv/)
 * Exposes voltage margin control for CPU Little (CL0), CPU Big (CL1) and GPU (G3D)
 * via Samsung CAL-IF / ACPM IPC with hard safety limits.
 */

#include <linux/kernel.h>
#include <linux/module.h>
#include <linux/kobject.h>
#include <linux/sysfs.h>
#include <linux/mutex.h>
#include <soc/samsung/cal-if.h>
#include <dt-bindings/clock/exynos9610.h>

#define EXYNOS_UV_MIN_UV	(-100000)	/* -100 mV hard lower limit */
#define EXYNOS_UV_MAX_UV	(25000)		/* +25 mV hard upper limit */
#define EXYNOS_UV_STEP_UV	(6250)		/* PMIC voltage step: 6.25 mV */

static DEFINE_MUTEX(uv_lock);
static struct kobject *uv_kobj;

static int uv_cpu_cl0;
static int uv_cpu_cl1;
static int uv_gpu;

static int clamp_and_align_uv(int raw_uv)
{
	int clamped = clamp_t(int, raw_uv, EXYNOS_UV_MIN_UV, EXYNOS_UV_MAX_UV);

	return (clamped / EXYNOS_UV_STEP_UV) * EXYNOS_UV_STEP_UV;
}

static ssize_t apply_domain_uv(unsigned int cal_id, int *store_var,
			       const char *buf, size_t count)
{
	int val, aligned;

	if (kstrtoint(buf, 10, &val))
		return -EINVAL;

	aligned = clamp_and_align_uv(val);

	mutex_lock(&uv_lock);
	cal_dfs_set_volt_margin(cal_id, aligned);
	*store_var = aligned;
	mutex_unlock(&uv_lock);

	pr_info("exynos_uv: domain=0x%x margin=%d uV\n", cal_id, aligned);
	return count;
}

static ssize_t cpu_cl0_show(struct kobject *kobj, struct kobj_attribute *attr, char *buf)
{
	return scnprintf(buf, PAGE_SIZE, "%d\n", uv_cpu_cl0);
}

static ssize_t cpu_cl0_store(struct kobject *kobj, struct kobj_attribute *attr,
			     const char *buf, size_t count)
{
	return apply_domain_uv(ACPM_DVFS_CPUCL0, &uv_cpu_cl0, buf, count);
}

static ssize_t cpu_cl1_show(struct kobject *kobj, struct kobj_attribute *attr, char *buf)
{
	return scnprintf(buf, PAGE_SIZE, "%d\n", uv_cpu_cl1);
}

static ssize_t cpu_cl1_store(struct kobject *kobj, struct kobj_attribute *attr,
			     const char *buf, size_t count)
{
	return apply_domain_uv(ACPM_DVFS_CPUCL1, &uv_cpu_cl1, buf, count);
}

static ssize_t gpu_show(struct kobject *kobj, struct kobj_attribute *attr, char *buf)
{
	return scnprintf(buf, PAGE_SIZE, "%d\n", uv_gpu);
}

static ssize_t gpu_store(struct kobject *kobj, struct kobj_attribute *attr,
			 const char *buf, size_t count)
{
	return apply_domain_uv(ACPM_DVFS_G3D, &uv_gpu, buf, count);
}

static struct kobj_attribute cpu_cl0_attr = __ATTR(cpu_cl0, 0664, cpu_cl0_show, cpu_cl0_store);
static struct kobj_attribute cpu_cl1_attr = __ATTR(cpu_cl1, 0664, cpu_cl1_show, cpu_cl1_store);
static struct kobj_attribute gpu_attr     = __ATTR(gpu,     0664, gpu_show,     gpu_store);

static struct attribute *exynos_uv_attrs[] = {
	&cpu_cl0_attr.attr,
	&cpu_cl1_attr.attr,
	&gpu_attr.attr,
	NULL,
};

static const struct attribute_group exynos_uv_attr_group = {
	.attrs = exynos_uv_attrs,
};

static int __init exynos_uv_sysfs_init(void)
{
	int ret;

	uv_kobj = kobject_create_and_add("exynos_uv", kernel_kobj);
	if (!uv_kobj)
		return -ENOMEM;

	ret = sysfs_create_group(uv_kobj, &exynos_uv_attr_group);
	if (ret) {
		kobject_put(uv_kobj);
		uv_kobj = NULL;
		return ret;
	}

	pr_info("exynos_uv: sysfs interface ready at /sys/kernel/exynos_uv/\n");
	return 0;
}

late_initcall(exynos_uv_sysfs_init);
