"""Build aggregate tables and scientific charts from actual CloudSim CSV output."""
import csv, json, pathlib, statistics, collections
ROOT=pathlib.Path(__file__).resolve().parent
def read(p):
    with p.open(encoding='utf-8-sig',newline='') as f:return list(csv.DictReader(f))
def export(path, rows, keys):
    with path.open('w',encoding='utf-8',newline='') as f:
        w=csv.DictWriter(f,fieldnames=keys);w.writeheader();w.writerows(rows)
def main():
    rows=[read(p)[0] for p in sorted((ROOT/'results').glob('*/metrics.csv')) if not read(p)[0]['group'].startswith(('custom','enh_'))]
    keys=list(rows[0]);export(ROOT/'results/all_metrics.csv',rows,keys)
    fields=['energy_kwh','migrations','overall_sla','slatah','pdm','slav','mean_active_hosts','esv_kwh']
    mainrows=[r for r in rows if r['group']=='main']
    summary={'main':{},'days':{},'sensitivity':{},'scale':{},'paired':[]}
    for policy in ('iqrmc','adaptive'):
        group=[r for r in mainrows if r['policy']==policy]
        summary['main'][policy]={k:{'mean':statistics.mean(float(r[k]) for r in group),
                                   'sd':statistics.stdev(float(r[k]) for r in group)} for k in fields}
    summary['reduction_ratio_of_means']={k:1-summary['main']['adaptive'][k]['mean']/summary['main']['iqrmc'][k]['mean'] for k in fields}
    for day in ('20110303','20110306','20110309'):
        summary['days'][day]={p:{k:statistics.mean(float(r[k]) for r in mainrows if r['day']==day and r['policy']==p) for k in fields} for p in ('iqrmc','adaptive')}
    for g in ('main','cooldown0','cooldown1800','noPrediction'):
        group=[r for r in rows if r['group']==g and r['day']=='20110303' and r['policy']=='adaptive']
        summary['sensitivity'][g]={k:statistics.mean(float(r[k]) for r in group) for k in fields}
    for r in rows:
        if r['group']=='original':summary['scale'][r['policy']]={k:float(r[k]) for k in fields}
    controls=[r for r in rows if r['group']=='sanity']
    if len(controls)==15:
        summary['sanity']={k:statistics.mean(float(r[k]) for r in controls) for k in fields}
        summary['sanity_reduction']={k:1-summary['main']['adaptive'][k]['mean']/summary['sanity'][k] for k in fields}
    fullcontrol=[r for r in rows if r['group']=='sanity_scale']
    if fullcontrol:summary['scale_sanity']={k:float(fullcontrol[0][k]) for k in fields}
    diagnostics=[]
    for r in rows:
        moves=read(ROOT/'results'/r['case_id']/'migrations.csv')
        counts=collections.Counter((e['time_s'],e['vm_id']) for e in moves)
        diagnostics.append({'case_id':r['case_id'],'policy':r['policy'],'group':r['group'],
                            'completion_records':len(moves),
                            'duplicate_vm_time_records':sum(v-1 for v in counts.values() if v>1)})
    export(ROOT/'results/migration_diagnostics.csv',diagnostics,list(diagnostics[0]))
    summary['reference_duplicates']={g:sum(r['duplicate_vm_time_records'] for r in diagnostics if r['policy']=='iqrmc' and r['group']==g) for g in ('main','original')}
    paired=[]
    for day in ('20110303','20110306','20110309'):
        for seed in (11,22,33,44,55):
            a=next(r for r in mainrows if r['day']==day and r['seed']==str(seed) and r['policy']=='iqrmc')
            b=next(r for r in mainrows if r['day']==day and r['seed']==str(seed) and r['policy']=='adaptive')
            row={'day':day,'seed':seed,'iqr_energy':float(a['energy_kwh']),'aea_energy':float(b['energy_kwh']),
                 'iqr_migrations':int(a['migrations']),'aea_migrations':int(b['migrations']),
                 'iqr_overall_percent':float(a['overall_sla'])*100,'aea_overall_percent':float(b['overall_sla'])*100,
                 'energy_reduction_percent':100*(1-float(b['energy_kwh'])/float(a['energy_kwh']))}
            paired.append(row)
    summary['paired']=paired
    (ROOT/'results/analysis_summary.json').write_text(json.dumps(summary,indent=2),encoding='utf-8')
    export(ROOT/'results/paired_comparison.csv',paired,list(paired[0]))
    import matplotlib
    matplotlib.use('Agg')
    import matplotlib.pyplot as plt
    import numpy as np
    plt.rcParams.update({'font.family':'Arial','font.size':11,'axes.spines.top':False,'axes.spines.right':False,
                         'axes.titleweight':'bold','axes.labelcolor':'#173B54','text.color':'#173B54',
                         'axes.edgecolor':'#AEBEC7','grid.color':'#E3EAEE','savefig.bbox':'tight'})
    chartdir=ROOT/'dokumente/figura';chartdir.mkdir(parents=True,exist_ok=True)
    colors=['#447A9C','#008577'];labels=['IQR–MC','AEA–IQR–MC']
    def save(fig,name):
        fig.savefig(chartdir/(name+'.png'),dpi=220);fig.savefig(chartdir/(name+'.svg'));plt.close(fig)
    fig,axes=plt.subplots(1,3,figsize=(11.5,3.6),layout='constrained')
    for ax,k,title,mult in zip(axes,('energy_kwh','migrations','overall_sla'),('Energjia (kWh)','Migrimet (numër)','Mungesa e CPU-së (%)'),(1,1,100)):
        means=[summary['main'][p][k]['mean']*mult for p in ('iqrmc','adaptive')]
        ax.bar(labels,means,color=colors,width=.58);ax.set_title(title,fontsize=12);ax.grid(axis='y',alpha=.6);ax.set_axisbelow(True)
        ax.set_ylim(0,max(means)*1.22)
        for i,v in enumerate(means):ax.text(i,v+max(means)*.025,f'{v:.3f}' if k=='overall_sla' else f'{v:,.2f}',ha='center',fontsize=11,fontweight='bold')
        ax.tick_params(axis='x',labelsize=10)
    save(fig,'krahasimi_kryesor')
    fig,axes=plt.subplots(1,2,figsize=(10.7,3.8),layout='constrained')
    for ax,k,ylabel in zip(axes,('energy_kwh','migrations'),('Energjia (kWh)','Migrimet')):
        x=np.arange(3)
        for i,p in enumerate(('iqrmc','adaptive')):
            vals=[summary['days'][d][p][k] for d in summary['days']]
            bars=ax.bar(x+(i-.5)*.34,vals,.34,color=colors[i],label=labels[i]);ax.bar_label(bars,fmt='%.1f',padding=3,fontsize=9)
        ax.set_xticks(x,['03.03.2011','06.03.2011','09.03.2011']);ax.set_ylabel(ylabel);ax.set_ylim(0,ax.get_ylim()[1]*1.12);ax.grid(axis='y',alpha=.6);ax.set_axisbelow(True)
    axes[0].legend(frameon=False,loc='upper right');save(fig,'rezultatet_sipas_diteve')
    fig,axes=plt.subplots(1,2,figsize=(10.7,3.7),layout='constrained')
    for p,col,label in zip(('iqrmc','adaptive'),colors,labels):
        ss=read(ROOT/'results'/f'main_20110303_s11_{p}'/'timeseries.csv')
        # Keep the last state at each timestamp, including post-migration corrections.
        bytime={float(r['time_s']):r for r in ss};ts=sorted(bytime)
        axes[0].plot([t/3600 for t in ts],[float(bytime[t]['energy_kwh']) for t in ts],c=col,label=label,lw=1.7)
        # 5-minute sampling for an uncluttered host-count plot.
        select=[t for t in ts if abs((t-.1)%300)<.01 or t==86400]
        axes[1].plot([t/3600 for t in select],[int(bytime[t]['active_hosts']) for t in select],c=col,label=label,lw=1.2,alpha=.9)
    axes[0].set_ylabel('Energji kumulative (kWh)');axes[1].set_ylabel('Hosta me CPU aktive')
    for ax in axes:ax.set_xlabel('Koha e simuluar (orë)');ax.set_xlim(0,24);ax.grid(alpha=.5)
    axes[0].legend(frameon=False);save(fig,'ecuria_24_ore')
    fig,ax=plt.subplots(figsize=(9.5,4),layout='constrained')
    variants=['cooldown0','main','cooldown1800','noPrediction'];names=['Pritje 0 s','Pritje 900 s','Pritje 1800 s','Pa parashikim']
    for g,label,col in zip(variants,names,['#9A6736','#008577','#447A9C','#9C5A7D']):
        r=summary['sensitivity'][g];ax.scatter(r['energy_kwh'],r['migrations'],s=85,c=col)
        ax.annotate(label,(r['energy_kwh'],r['migrations']),xytext=(8,7),textcoords='offset points',fontsize=11)
    ax.set_xlim(18.1,22.6);ax.set_ylim(200,510);ax.set_xlabel('Energjia mesatare (kWh)');ax.set_ylabel('Migrimet mesatare');ax.grid(alpha=.5)
    save(fig,'ndjeshmeria')
    print('Wrote metrics, paired comparisons, migration diagnostics, summary and 4 chart sets')
if __name__=='__main__':main()
