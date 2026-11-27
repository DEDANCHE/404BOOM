#include "AudioCore.h"
#include <cstdio>
#include <cstdlib>
#include <new>
#include <thread>
#include <limits>

static std::atomic<bool> tracking{false};
static std::atomic<int> allocations{0};
void* operator new(std::size_t n) {if(tracking.load())allocations.fetch_add(1);if(void* p=std::malloc(n))return p;throw std::bad_alloc();}
void operator delete(void* p) noexcept {std::free(p);}
void operator delete(void* p,std::size_t) noexcept {std::free(p);}
#define CHECK(x) do {if(!(x)){std::fprintf(stderr,"FAIL line %d: %s\n",__LINE__,#x);std::exit(1);}}while(0)
using namespace boom;
int main() {
    {
        Mixer m; Sample s; s.pcm.assign(1000,.1f); s.refs=1;
        GrooveBank b; b.requestId=42; b.samples[12]=&s; b.masks[0]=1u<<12; b.delays[12]=6; b.gains[12]=101.f/127.f;
        Command c; c.kind=Kind::Groove; c.bank=&b; CHECK(m.enqueue(c));
        std::array<float,400> out{}; tracking=true; m.render(out.data(),400); tracking=false;
        for(int i=0;i<300;i++) CHECK(out[i]==0); CHECK(out[300]>.07f);
        Mixer::GrooveEvent e; CHECK(m.grooveEvents.pop(e)); CHECK(e.mask==0); CHECK(m.grooveEvents.pop(e));
        CHECK(e.frame==300 && e.mask==(1u<<12) && e.requestId==42);
        CHECK(e.packedVelocities[0]==0 && e.packedVelocities[1]==(uint64_t{101}<<32)); m.reset();
    }
    {
        Mixer m; Sample s; s.pcm.assign(1000,.1f); s.refs=1;
        GrooveBank b; b.samples[0]=&s; b.masks[0]=1; b.gains[0]=.5f;
        Command c; c.kind=Kind::Groove; c.bank=&b; CHECK(m.enqueue(c));
        std::array<float,32> out{}; m.render(out.data(),32); CHECK(out[0]>.045f && out[0]<.055f);
        Mixer::GrooveEvent e; CHECK(m.grooveEvents.pop(e)); CHECK(e.mask==1 && e.packedVelocities[0]==64); m.reset();
    }
    {
        Mixer mixer; Sample sample; sample.pcm.assign(2048,.1f); sample.refs=1;
        GrooveBank bank; bank.samples[0]=&sample; bank.masks[0]=1;
        Command command; command.kind=Kind::Groove; command.bank=&bank;
        CHECK(mixer.enqueue(command));
        std::array<float,512> out{};
        mixer.render(out.data(),1);
        CHECK(sample.refs==2);
        command={}; command.kind=Kind::StopGrooveForReload;
        CHECK(mixer.enqueue(command));
        mixer.render(out.data(),out.size());
        CHECK(bank.finished && sample.refs==1 && out[0]>.09f && out.back()==0);
    }
    {
        Mixer m;Sample s;s.pcm.assign(1000,.1f);s.refs=1;
        Command c;c.kind=Kind::Play;c.sample=&s;c.frame=73;CHECK(m.enqueue(c));
        std::array<float,300> out{};tracking=true;m.render(out.data(),137);tracking=false;
        for(int i=0;i<73;i++)CHECK(out[i]==0);CHECK(out[73]>.09f);
        m.render(out.data(),163);CHECK(m.clock==300);m.reset();CHECK(s.refs==0);
    }
    {
        Mixer m;Sample bass,hat;bass.pcm.assign(2000,.1f);hat.pcm.assign(2000,0);
        bass.refs=1;Command b;b.kind=Kind::Play;b.sample=&bass;b.group=2;CHECK(m.enqueue(b));
        std::array<float,512> out{};m.render(out.data(),256);
        hat.refs=1;Command h;h.kind=Kind::Play;h.sample=&hat;h.group=1;CHECK(m.enqueue(h));m.render(out.data(),512);
        CHECK(out[511]>.09f);m.reset();CHECK(bass.refs==0 && hat.refs==0);
    }
    {
        Mixer m;Sample s,quiet;s.pcm.assign(2000,.02f);quiet.pcm.assign(2000,0);
        for(int i=0;i<16;i++){s.refs.fetch_add(1);Command c;c.kind=Kind::Play;c.sample=&s;CHECK(m.enqueue(c));}
        std::array<float,512> out{};m.render(out.data(),256);float previous=out[255];
        quiet.refs=1;Command c;c.kind=Kind::Play;c.sample=&quiet;CHECK(m.enqueue(c));
        tracking=true;m.render(out.data(),512);tracking=false;
        CHECK(std::abs(out[0]-previous)<.001f);CHECK(out[300]<previous);m.reset();CHECK(s.refs==0 && quiet.refs==0);
    }
    {
        Mixer m;Sample kick;kick.pcm.assign(4,.1f);GrooveBank bank;
        bank.samples[0]=&kick;bank.masks.fill(1);bank.bpm=120;bank.swing=60;
        Command c;c.kind=Kind::Groove;c.bank=&bank;CHECK(m.enqueue(c));
        std::vector<float> out(48000);tracking=true;m.render(out.data(),48000);tracking=false;
        CHECK(out[0]>.09f);CHECK(out[6600]>.09f);CHECK(out[12000]>.09f);CHECK(out[18600]>.09f);
        CHECK(out[6599]==0 && out[11999]==0);m.reset();CHECK(bank.finished && kick.refs==0);
    }
    {
        Sample kick;kick.pcm.assign(4,.1f);
        GrooveBank active,queued,restarted;
        for(auto* bank:{&active,&queued,&restarted}){
            bank->samples[0]=&kick;bank->masks.fill(1);bank->bpm=120;
        }
        Mixer m;
        Command groove;groove.kind=Kind::Groove;groove.bank=&active;
        CHECK(m.enqueue(groove));
        std::vector<float> out(7000);
        m.render(out.data(),1);
        Command filter;filter.kind=Kind::MacroFilter;
        for(int i=0;i<255;i++)CHECK(m.enqueue(filter));
        groove.bank=&queued;CHECK(m.enqueue(groove));
        Command stop;stop.kind=Kind::StopGroove;CHECK(m.enqueue(stop));
        m.render(out.data(),7000);
        CHECK(active.finished && m.currentStep==-1 && out[5999]==0);
        for(int i=0;i<4;i++)m.render(out.data(),64);
        CHECK(queued.finished && m.currentStep==-1);
        groove.bank=&restarted;CHECK(m.enqueue(groove));
        m.render(out.data(),64);
        CHECK(m.currentStep==0 && out[0]>.09f);
        m.reset();CHECK(kick.refs==0 && restarted.finished);
    }
    {
        Mixer mixer;
        Command note;note.kind=Kind::BassOn;note.note=36;note.token=17;note.held=true;
        note.bass.p[0]=2;note.bass.p[1]=80;note.bass.p[2]=.8f;note.bass.p[3]=25;
        note.bass.p[12]=.3f;note.bass.p[32]=-1;note.bass.p[38]=120;
        CHECK(mixer.enqueue(note));
        std::array<float,4800> audio{};
        mixer.render(audio.data(),audio.size());
        Command filter;filter.kind=Kind::MacroFilter;
        for(int i=0;i<256;i++)CHECK(mixer.enqueue(filter));
        Command release;release.kind=Kind::BassOff;release.token=17;
        CHECK(mixer.enqueue(release));
        mixer.render(audio.data(),audio.size());
        CHECK(audio.back()==0);
        for(int i=0;i<4;i++)mixer.render(audio.data(),audio.size());
        CHECK(mixer.enqueue(note));mixer.render(audio.data(),audio.size());
        CHECK(std::abs(audio.back())>.001f);
    }
    {
        Mixer mixer;
        Sample kick,hat;kick.pcm.assign(4,.1f);hat.pcm.assign(4,.1f);
        GrooveBank bank;bank.samples[0]=&kick;bank.samples[1]=&hat;
        bank.groups[0]=bank.groups[1]=2;bank.masks[0]=7;
        Command command;command.kind=Kind::Groove;command.bank=&bank;
        CHECK(mixer.enqueue(command));
        std::vector<float> audio(6001);
        mixer.render(audio.data(),audio.size());
        Mixer::GrooveEvent event;
        CHECK(mixer.grooveEvents.pop(event));
        CHECK(event.frame==0 && event.step==0 && event.mask==2 && event.bpm==120);
        CHECK(mixer.grooveEvents.pop(event));
        CHECK(event.frame==6000 && event.step==1 && event.mask==0);
        mixer.reset();
        CHECK(!mixer.grooveEvents.pop(event));
    }
    {
        SpscQueue<int,256> q;std::atomic<bool> valid{true};
        std::thread producer([&]{for(int i=0;i<100000;i++)while(!q.push(i))std::this_thread::yield();});
        for(int i=0;i<100000;i++){int value;while(!q.pop(value))std::this_thread::yield();if(value!=i)valid=false;}
        producer.join();CHECK(valid);
    }
    {
        Live808 voice;BassPatch p;p.p[4]=0;p.p[6]=0;p.p[9]=0;p.p[12]=.3f;p.p[32]=-1;p.p[33]=0;
        voice.on(p,36,1,false,true,1);double energy=0;int crossings=0;float prev=0;
        tracking=true;
        for(int i=0;i<48000;i++){float x=voice.tick();CHECK(std::isfinite(x));if(i>24000){energy+=x*x;if(prev<=0 && x>0)crossings++;}prev=x;}
        tracking=false;CHECK(energy>10);CHECK(crossings>=32 && crossings<=34);
        voice.on(p,48,1,true,true,2);voice.off(1);CHECK(voice.active);
        voice.off(2);for(int i=0;i<48000;i++)voice.tick();CHECK(!voice.active);
    }
    {
        Live808 voice;BassPatch p;p.p[0]=2;p.p[4]=0;p.p[6]=0;p.p[12]=.5f;p.p[14]=120;p.p[32]=-1;p.p[35]=static_cast<float>(TextureMode::TechnoRumble);p.p[38]=128;
        voice.on(p,36,1,false,true,1);
        float beforeRetrigger=0;for(int i=0;i<2400;i++)beforeRetrigger=voice.tick();
        voice.on(p,48,1,false,true,2);
        float afterRetrigger=voice.tick();
        CHECK(std::abs(afterRetrigger-beforeRetrigger)<0.05f);
        // Non-legato retrigger without explicit glideFromNote jumps immediately to targetHz (48 -> 130.8 Hz, ~13 crossings in first 0.1s).
        int earlyCrossings=0;float prev=0;
        tracking=true;
        for(int i=0;i<24000;i++){float x=voice.tick();CHECK(std::isfinite(x));if(i<4800 && prev<=0 && x>0)earlyCrossings++;prev=x;}
        tracking=false;CHECK(earlyCrossings>=12 && earlyCrossings<=14);
    }
    {
        Mixer m;
        Command mf;mf.kind=Kind::MacroFilter;mf.macroMode=1;mf.macroCutoff=900.f;mf.macroQ=1.6f;CHECK(m.enqueue(mf));
        Command c;c.kind=Kind::BassOn;c.note=36;c.token=7;c.gain=0.8f;c.held=true;CHECK(m.enqueue(c));
        std::array<float,256> out{};double energy=0;
        tracking=true;
        for(int blk=0;blk<20;blk++){m.render(out.data(),256);for(float x:out){CHECK(std::isfinite(x));energy+=x*x;}}
        tracking=false;
        CHECK(energy>0.5);
        Command off;off.kind=Kind::BassOff;off.token=7;CHECK(m.enqueue(off));
        m.reset();
    }
    {
        Mixer m; Command c; c.kind=Kind::BassOn; c.gain=.8f; c.note=36;
        for(int i: {15,16,18,35}) c.bass.p[i]=1e30f;
        c.bass.p[32]=36; c.bass.p[33]=std::numeric_limits<float>::quiet_NaN();
        CHECK(m.enqueue(c)); std::array<float,256> out{};
        m.render(nullptr,256); m.render(out.data(),256,0); CHECK(m.clock==0);
        m.render(out.data(),256); for(float x:out) CHECK(std::isfinite(x));
        m.reset();
    }
    CHECK(allocations==0);
    std::puts("PASS: frame offsets, arbitrary buffers, choke isolation, steal fades, swing, SPSC concurrency, live 808 pitch/gates, zero callback allocations");
}
