"""Independently verify the enhanced experiments and build their tables/figures.
Python only analyses Java CloudSim exports; it does not simulate the cloud.
"""
import argparse,csv,json,pathlib,statistics,collections,math
from verify_results import verify_case,read,check_close
ROOT=pathlib.Path(__file__).resolve().parent
FIELDS=['energy_kwh','migrations','overall_sla','slatah','pdm','slav','esv_kwh','mean_active_hosts']
def export(p,rows):
    with p.open('w',newline='',encoding='utf-8') as f:
        w=csv.DictWriter(f,fieldnames=list(rows[0]));w.writeheader();w.writerows(rows)
def summarize(rows):
    return {k:{'mean':statistics.mean(float(r[k]) for r in rows),
        'sd':statistics.stdev(float(r[k]) for r in rows) if len(rows)>1 else 0} for k in FIELDS}
def properties(path):
    return dict(line.split('=',1) for line in path.read_text(encoding='utf-8').splitlines()
                if line and not line.startswith(('#','!')) and '=' in line)

def verify_calibration(root, rows):
    selection=json.loads((root/'results/calibration_selection.json').read_text(encoding='utf-8'))
    training=[r for r in rows if r['group'].startswith('enh_train_')]
    testing=[r for r in rows if not r['group'].startswith('enh_train_')]
    train_days={r['day'] for r in training};test_days={r['day'] for r in testing}
    assert train_days=={selection['training_day']}, ('training day',train_days)
    assert train_days.isdisjoint(test_days), ('training/test overlap',train_days,test_days)
    assert set(selection['test_days'])==test_days, ('test day manifest',test_days)
    seeds={str(seed) for seed in selection['training_seeds']}
    assert len(seeds)==5 and seeds=={'11','22','33','44','55'} and len(training)==250
    baseline=[r for r in training if r['group']=='enh_train_base']
    assert len(baseline)==5 and {r['seed'] for r in baseline}==seeds
    assert all(r['policy']=='iqrmc_safe' for r in baseline)
    baseline_by_seed={r['seed']:r for r in baseline}
    grid=read(root/'results/calibration.csv')
    expected_grid=[(risk,cooldown,low_load) for risk in (0,.2,.4)
                   for cooldown in (0,900,1800) for low_load in (.05,.1,.2,.3,.4)]
    expected_grid.extend((0,1800,low_load) for low_load in (.5,.6,.7,.8))
    assert [(float(r['risk_weight']),float(r['cooldown_s']),float(r['low_load']))
            for r in grid]==expected_grid
    scores=[]
    for item,(risk,cooldown,low_load) in zip(grid,expected_grid):
        group=f'enh_train_r{int(risk*10)}c{cooldown}l{int(low_load*100)}'
        assert item['config']==group
        runs=[r for r in training if r['group']==group]
        assert len(runs)==5 and {r['seed'] for r in runs}==seeds
        assert all(r['policy']=='adaptive' for r in runs)
        energy=statistics.mean(float(r['energy_kwh']) for r in runs)
        migrations=statistics.mean(float(r['migrations']) for r in runs)
        deficit=statistics.mean(float(r['overall_sla']) for r in runs)
        energy_sd=statistics.stdev(float(r['energy_kwh']) for r in runs)
        migration_sd=statistics.stdev(float(r['migrations']) for r in runs)
        deficit_sd=statistics.stdev(float(r['overall_sla']) for r in runs)
        by_seed={r['seed']:r for r in runs}
        per_seed_scores=[float(by_seed[seed]['energy_kwh'])/float(baseline_by_seed[seed]['energy_kwh'])
            +.05*float(by_seed[seed]['migrations'])/max(1,float(baseline_by_seed[seed]['migrations']))
            +100*float(by_seed[seed]['overall_sla']) for seed in sorted(seeds)]
        score=statistics.mean(per_seed_scores);score_sd=statistics.stdev(per_seed_scores)
        for key,value in (('mean_energy_kwh',energy),('sd_energy_kwh',energy_sd),
                          ('mean_migrations',migrations),('sd_migrations',migration_sd),
                          ('mean_cpu_deficit',deficit),('sd_cpu_deficit',deficit_sd),
                          ('score',score),('sd_score',score_sd)):
            check_close((group,key),float(item[key]),value)
        for run in runs:
            params=properties(root/'results'/run['case_id']/'run.properties')
            check_close((group,'training cooldown'),float(params['adaptive.cooldown.s']),cooldown)
            check_close((group,'training risk'),float(params['adaptive.risk.weight']),risk)
            check_close((group,'training low load'),float(params['adaptive.low.load']),low_load)
        scores.append(score)
    selected=grid[min(range(len(scores)),key=scores.__getitem__)]
    assert selection['selected']==selected['config'], ('calibration winner',selection,selected)
    for key in ('cooldown_s','risk_weight','low_load','score'):
        check_close(('selected',key),float(selection[key]),float(selected[key]))
    expected_counts={'enh_main':30,'enh_network_50m':10}
    labels=('noPrediction','cooldown0','risk0','horizon900','horizon3600','lowLoad60')
    expected_counts.update({f'enh_ablation_{label}':2 for label in labels})
    assert collections.Counter(r['group'] for r in testing)==expected_counts, 'test scenario inventory'
    for run in testing:
        params=properties(root/'results'/run['case_id']/'run.properties')
        expected={'adaptive.cooldown.s':float(selection['cooldown_s']),
                  'adaptive.risk.weight':float(selection['risk_weight']),
                  'adaptive.duration.weight':.05,'adaptive.payback.s':1800,
                  'adaptive.low.load':float(selection['low_load']),'network.core.kbps':10000000}
        group=run['group'];prediction='true'
        if group=='enh_network_50m':expected['network.core.kbps']=50000
        if group=='enh_ablation_noPrediction':prediction='false'
        if group=='enh_ablation_cooldown0':expected['adaptive.cooldown.s']=0
        if group=='enh_ablation_risk0':expected['adaptive.risk.weight']=0
        if group=='enh_ablation_horizon900':expected['adaptive.payback.s']=900
        if group=='enh_ablation_horizon3600':expected['adaptive.payback.s']=3600
        if group=='enh_ablation_lowLoad60':expected['adaptive.low.load']=.6
        for key,value in expected.items():check_close((run['case_id'],key),float(params[key]),value)
        assert params['adaptive.prediction']==prediction, (run['case_id'],'prediction lock')
        check_close((run['case_id'],'metric cooldown'),float(run['cooldown_s']),expected['adaptive.cooldown.s'])
        assert run['prediction']==prediction
    return selection

def verify_network_rate(reservation, vm, params, folder):
    source_used=float(reservation['source_used_bw_kbps'])
    target_used=float(reservation['target_used_bw_kbps'])
    vm_bw=float(reservation['vm_bw_kbps'])
    source_cap=float(reservation['source_uplink_kbps'])
    target_cap=float(reservation['target_uplink_kbps'])
    check_close((folder,'VM BW provenance'),vm_bw,float(vm['vm_bw_kbps']))
    assert 0<=source_used<=source_cap and 0<=target_used<=target_cap
    assert 0<=vm_bw<=source_used
    source_headroom=max(0,source_cap-max(0,source_used-vm_bw))
    target_headroom=target_cap-target_used
    share=float(params['network.host.migration.share'])
    tor=float(params['network.tor.kbps'])
    core=float(params['network.core.kbps'])
    links=reservation['links'].split(';')
    limits=[share*min(source_cap,target_cap),source_headroom,target_headroom,tor]
    if 'core' in links: limits.append(core)
    expected=min(limits)
    actual=float(reservation['rate_kbps'])
    check_close((folder,'bandwidth bounded by reservations'),actual,expected,2e-9)

def main(make_figures=True):
    grid=read(ROOT/'results/calibration.csv')
    active_train_groups={'enh_train_base'}|{r['config'] for r in grid}
    active_test_groups={'enh_main','enh_network_50m'}|{
        f'enh_ablation_{label}' for label in
        ('noPrediction','cooldown0','risk0','horizon900','horizon3600','lowLoad60')}
    folders=[]
    for metrics_file in (ROOT/'results').glob('enh_*/metrics.csv'):
        group=read(metrics_file)[0]['group']
        if group in active_train_groups|active_test_groups:
            folders.append(metrics_file.parent)
    folders=sorted(folders)
    assert len(folders)==302,len(folders)
    rows=[]; resource_samples=0; net_moves=0; peak_ram=peak_bw=0; pending=0;checks={}
    for folder in folders:
        m=read(folder/'metrics.csv')[0]
        moves=read(folder/'migrations.csv'); reservations=read(folder/'network_reservations.csv')
        future=[r for r in reservations if float(r['end_s'])>86400]
        params=properties(folder/'run.properties')
        assert params.get('measurement.schema')=='2', (folder,'rerun with full measurement coverage')
        assert float(params['metrics.start'])==0 and float(params['metrics.end'])==86400
        verify_case(folder,strict=True,pending=len(future),checks=checks)
        pending+=len(future)
        by_link=collections.defaultdict(list)
        manifest={r['vm_id']:r for r in read(folder/'workload_manifest.csv')}
        for r in reservations:
            start,end,requested=map(float,(r['start_s'],r['end_s'],r['requested_s']))
            assert start+1e-6>=requested and end>start
            vm=manifest[r['vm_id']]
            expected=float(vm['vm_ram_mb'])*8000/float(r['rate_kbps'])+.001
            check_close('network duration',end-start,expected,2e-6)
            verify_network_rate(r,vm,params,folder)
            for link in r['links'].split(';'): by_link[link].append((start,end))
        for intervals in by_link.values():
            intervals.sort(); assert all(a[1]<=b[0]+1e-6 for a,b in zip(intervals,intervals[1:])),folder
        net_moves+=len(reservations)
        for r in read(folder/'resource_state.csv'):
            ram,cap,bw,bcap=map(int,(r['ram_used_mb'],r['ram_capacity_mb'],r['bw_used_kbps'],r['bw_capacity_kbps']))
            assert 0<=ram<=cap and 0<=bw<=bcap,(folder,r)
            peak_ram=max(peak_ram,ram/cap);peak_bw=max(peak_bw,bw/bcap);resource_samples+=1
        rows.append(m)
        if len(rows)%12==0: print(f'Verified {len(rows)}/{len(folders)} experiments',flush=True)
    selection=verify_calibration(ROOT,rows)
    for group in ['enh_main','enh_network_50m']:
        pairs=collections.defaultdict(dict)
        for r in rows:
            if r['group']==group:pairs[(r['day'],r['seed'])][r['policy']]=ROOT/'results'/r['case_id']
        for pair in pairs.values():
            assert set(pair)=={'iqrmc_safe','adaptive'}
            for filename in ['workload_manifest.csv','initial_placement.csv']:
                assert (pair['adaptive']/filename).read_bytes()==(pair['iqrmc_safe']/filename).read_bytes()
    groups={g:{p:summarize([r for r in rows if r['group']==g and r['policy']==p])
        for p in sorted({r['policy'] for r in rows if r['group']==g})} for g in sorted({r['group'] for r in rows})}
    paired=[]
    for day in ['20110303','20110306','20110309']:
        for seed in [11,22,33,44,55]:
            a,b=[next(r for r in rows if r['group']=='enh_main' and r['day']==day and r['seed']==str(seed) and r['policy']==p) for p in ['iqrmc_safe','adaptive']]
            paired.append({'day':day,'seed':seed,**{f'{p}_{k}':float(r[k]) for p,r in [('base',a),('adaptive',b)] for k in FIELDS}})
    ci={}
    for k in FIELDS:
        delta=[r['adaptive_'+k]-r['base_'+k] for r in paired]
        mean=statistics.mean(delta);half=2.1447867*statistics.stdev(delta)/math.sqrt(15)
        ci[k]={'mean_difference':mean,'ci95_low':mean-half,'ci95_high':mean+half,'df':14}
    main_group=groups['enh_main']
    reductions={k:1-main_group['adaptive'][k]['mean']/main_group['iqrmc_safe'][k]['mean'] for k in FIELDS}
    summary={'runs':302,'measurement_schema':2,'calibration':selection,'groups':groups,
       'main_reductions':reductions,'paired_difference_ci95':ci,'pairs':paired,
       'days':{day:{p:summarize([r for r in rows if r['group']=='enh_main' and r['day']==day and r['policy']==p]) for p in ['iqrmc_safe','adaptive']} for day in ['20110303','20110306','20110309']}}
    (ROOT/'results/enhanced_summary.json').write_text(json.dumps(summary,indent=2),encoding='utf-8')
    export(ROOT/'results/enhanced_metrics.csv',rows);export(ROOT/'results/enhanced_pairs.csv',paired)
    report={'status':'PASS','runs_checked':302,'resource_samples_checked':resource_samples,'network_reservations_checked':net_moves,
       'pending_at_24h':pending,'max_ram_fraction':peak_ram,'max_bw_fraction':peak_bw,
       'measurement_start_s':0,'measurement_end_s':86400,
       'energy_intervals_checked':checks['energy_intervals_checked'],
       'checks':['independent time-weighted SLA integration','all host and VM histories cover 0 through 86400 s',
       'independent SPECpower energy integration and cumulative samples','every VM created',
       'same traces and initial placement in paired comparisons','RAM and BW provisioner capacity in all recorded states',
       'link reservations never overlap','migration rate bounded by the recorded endpoint BW reservations and link capacities',
       'RAM/bandwidth transfer units','completed plus pending equals requested migrations',
       'training day disjoint from all three test days','calibration objective and selected configuration recomputed',
       'locked parameters verified in every test run']}
    (ROOT/'results/enhanced_verification.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
    print(json.dumps({'verification':report,'main':main_group,'reductions':reductions,'ci':ci},indent=2))
    if make_figures: figures(summary,rows)
def figures(s,rows):
    import matplotlib;matplotlib.use('Agg')
    import matplotlib.pyplot as plt
    out=ROOT/'dokumente/figura';out.mkdir(exist_ok=True)
    plt.rcParams.update({'font.family':'DejaVu Sans','font.size':11,'axes.spines.top':False,'axes.spines.right':False})
    colors=['#204e75','#198478']; labels=['IQR-MC (pa dublime)','Adaptiv (i kalibruar)']
    fig,axs=plt.subplots(1,3,figsize=(12,3.6))
    for ax,(k,title,mult) in zip(axs,[('energy_kwh','Energjia (kWh)',1),('migrations','Migrimet',1),('overall_sla','Mungesa e CPU-së (%)',100)]):
        vals=[s['groups']['enh_main'][p][k]['mean']*mult for p in ['iqrmc_safe','adaptive']]
        ax.bar([0,1],vals,color=colors,width=.6);ax.set_xticks([0,1],['IQR-MC','Adaptiv']);ax.set_title(title)
        for x,v in enumerate(vals):ax.text(x,v,f'{v:.3f}' if mult==100 else f'{v:.1f}',ha='center',va='bottom')
        ax.set_ylim(0,max(vals)*1.22)
    fig.tight_layout();fig.savefig(out/'enhanced_main.png',dpi=190);plt.close(fig)
    fig,axs=plt.subplots(1,2,figsize=(10,3.8))
    for ax,(k,title,mult) in zip(axs,[('energy_kwh','Energjia (kWh)',1),('overall_sla','Mungesa e CPU-së (%)',100)]):
        for idx,p in enumerate(['iqrmc_safe','adaptive']):
            vals=[]
            for g in ['enh_main','enh_network_50m']:
                vals.append(statistics.mean(float(r[k])*mult for r in rows if r['group']==g and r['policy']==p and r['day']=='20110303'))
            ax.plot([0,1],vals,marker='o',label=labels[idx],color=colors[idx]);ax.set_title(title)
        ax.set_xticks([0,1],['Core 10 Gbit/s','Core 50 Mbit/s']);ax.legend(fontsize=8)
    fig.tight_layout();fig.savefig(out/'enhanced_network.png',dpi=190);plt.close(fig)
    fig,ax=plt.subplots(figsize=(9.2,3.7))
    for idx,p in enumerate(['iqrmc_safe','adaptive']):
        case=ROOT/'results'/f'enh_main_20110303_s11_{p}'
        ts=read(case/'timeseries.csv');ax.plot([float(r['time_s'])/3600 for r in ts],[float(r['energy_kwh']) for r in ts],color=colors[idx],label=labels[idx])
    ax.set_xlabel('Koha e simuluar (orë)');ax.set_ylabel('Energjia kumulative (kWh)');ax.legend();fig.tight_layout();fig.savefig(out/'enhanced_timeseries.png',dpi=190);plt.close(fig)
if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--no-figures',action='store_true',help='verify and export numeric results without matplotlib')
    main(make_figures=not parser.parse_args().no_figures)
